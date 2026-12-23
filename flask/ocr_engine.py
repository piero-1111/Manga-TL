"""
Motores de OCR del microservidor Flask.

Expone dos motores: japones (manga-ocr) y coreano (PaddleOCR PP-OCRv5).
Las dependencias pesadas se importan de forma perezosa para que el
servidor pueda iniciar aunque los modelos no esten instalados; en ese
caso los endpoints de OCR responden 503 con un mensaje claro.
"""

import importlib.util  # Deteccion de modulos instalados sin importarlos
import io  # Conversion de bytes a imagen
import logging  # Registro de eventos del modulo

logger = logging.getLogger(__name__)

# Dependencias opcionales para deteccion de regiones y decodificacion
try:
    import cv2  # OpenCV para detectar regiones de texto
    import numpy as np  # Numpy requerido por OpenCV
except Exception:  # pragma: no cover - depende del entorno
    cv2 = None
    np = None

try:
    from PIL import Image  # Pillow para abrir/croppear la imagen
except Exception:  # pragma: no cover - depende del entorno
    Image = None


class OcrError(RuntimeError):
    """Error generico del motor de OCR."""


class OcrUnavailableError(OcrError):
    """Error lanzado cuando el modelo o sus dependencias no estan disponibles."""


def _module_installed(name):
    """Devuelve True si el modulo indicado esta instalado en el entorno actual."""
    return importlib.util.find_spec(name) is not None


# Limites relativos al ancho de pagina para considerar un trazo como texto
_GLYPH_MAX_ASPECT = 8.5
_GLYPH_MIN_THICKNESS_PX = 1.8
_GLYPH_MIN_THICKNESS_RATIO = 0.0019


def _odd_size(value):
    """Devuelve un tamano de kernel impar y positivo."""
    size = max(1, int(value))
    return size if size % 2 == 1 else size + 1


def _glyph_mask(gray, dark):
    """
    Construye una mascara con los componentes oscuros compatibles con texto.

    Filtra por tamano, proporcion y grosor minimo del trazo para descartar
    lineas largas del dibujo, tramas y manchas solidas que no son letras.

    @param gray imagen en escala de grises (numpy array)
    @param dark imagen binaria con los pixeles oscuros en blanco
    @return mascara binaria con los trazos de texto candidatos
    """
    height, width = gray.shape[:2]
    max_side = max(40, int(width * 0.065))
    max_area = max(700, int(width * height * 0.0018))
    min_thickness = max(_GLYPH_MIN_THICKNESS_PX, width * _GLYPH_MIN_THICKNESS_RATIO)

    component_count, labels, stats, _ = cv2.connectedComponentsWithStats(
        (dark > 0).astype(np.uint8), connectivity=8
    )
    mask = np.zeros_like(dark)
    for index in range(1, component_count):
        x, y, w, h, area = (int(value) for value in stats[index])
        if area < 6 or area > max_area:
            continue
        if w < 2 or h < 2 or w > max_side or h > max_side:
            continue
        if max(w, h) > min(w, h) * _GLYPH_MAX_ASPECT:
            continue
        if area / float(max(w, h)) < min_thickness:
            continue
        mask[labels == index] = 255
    return mask


def _is_duplicate_region(candidate, kept):
    """Indica si una caja se solapa lo suficiente con otra ya aceptada."""
    x, y, w, h = candidate[:4]
    for other in kept:
        ox, oy, ow, oh = other[:4]
        ix0 = max(x, ox)
        iy0 = max(y, oy)
        ix1 = min(x + w, ox + ow)
        iy1 = min(y + h, oy + oh)
        if ix1 <= ix0 or iy1 <= iy0:
            continue
        intersection = float((ix1 - ix0) * (iy1 - iy0))
        smaller = float(min(w * h, ow * oh))
        if smaller > 0 and intersection / smaller > 0.35:
            return True
    return False


def _collect_inside_glyphs(filled, x, y, width, height, glyph_labels, glyph_stats):
    """
    Selecciona los trazos de texto que caen dentro del interior de un globo.

    @param filled mascara rellena del globo en coordenadas de su recorte
    @param x origen horizontal del globo en la pagina
    @param y origen vertical del globo en la pagina
    @param width ancho del recorte del globo
    @param height alto del recorte del globo
    @param glyph_labels etiquetas de los componentes de texto de la pagina
    @param glyph_stats estadisticas de los componentes de texto de la pagina
    @return lista de cajas (x, y, width, height) de los trazos interiores
    """
    glyphs = []
    for index in range(1, len(glyph_stats)):
        gx, gy, gw, gh, _ = (int(value) for value in glyph_stats[index])
        fx0 = max(gx, x)
        fy0 = max(gy, y)
        fx1 = min(gx + gw, x + width)
        fy1 = min(gy + gh, y + height)
        if fx1 <= fx0 or fy1 <= fy0:
            continue
        glyph_pixels = glyph_labels[gy:gy + gh, gx:gx + gw] == index
        zone = filled[fy0 - y:fy1 - y, fx0 - x:fx1 - x] > 0
        inside = glyph_pixels[fy0 - gy:fy1 - gy, fx0 - gx:fx1 - gx]
        if inside.size == 0:
            continue
        glyph_ink = float(inside.sum())
        if glyph_ink <= 0:
            continue
        if float(np.logical_and(inside, zone).sum()) / glyph_ink > 0.75:
            glyphs.append((gx, gy, gw, gh))
    return glyphs


def _detect_bubble_regions(gray, dark):
    """
    Detecta globos blancos con texto agrupando todos los trazos de cada globo.

    Se parte del interior blanco de los globos: se aplica una apertura
    morfologica para separar el interior de puentes finos con el fondo y se
    rellena su contorno. Todos los trazos de texto dentro de un mismo globo se
    devuelven en una unica caja, evitando dividir un globo en varias regiones.
    Los globos parcialmente abiertos o demasiado grandes se descartan para no
    confundir fondos de pagina con globos.

    @param gray imagen en escala de grises (numpy array)
    @param dark imagen binaria con los pixeles oscuros en blanco
    @return lista de tuplas (x, y, width, height) con la zona de texto
    """
    height, width = gray.shape[:2]
    page_area = float(width * height)
    padding = max(4, int(round(width * 0.005)))

    glyph_mask = _glyph_mask(gray, dark)
    if not glyph_mask.any():
        return []
    glyph_count, glyph_labels, glyph_stats, _ = cv2.connectedComponentsWithStats(
        (glyph_mask > 0).astype(np.uint8), connectivity=8
    )
    if glyph_count <= 1:
        return []

    kernel_sizes = sorted({
        min(31, max(5, _odd_size(round(width * ratio))))
        for ratio in (0.008, 0.012, 0.016)
    })
    candidates = []
    for threshold in (235, 225):
        white = (gray >= threshold).astype(np.uint8) * 255
        for kernel_size in kernel_sizes:
            kernel = cv2.getStructuringElement(
                cv2.MORPH_ELLIPSE, (kernel_size, kernel_size)
            )
            opened = cv2.morphologyEx(white, cv2.MORPH_OPEN, kernel)
            count, labels, stats, _ = cv2.connectedComponentsWithStats(
                opened, connectivity=8
            )
            for index in range(1, count):
                x, y, w, h, area = (int(value) for value in stats[index])
                if area < page_area * 0.0015 or area > page_area * 0.15:
                    continue
                if w > width * 0.62 or h > height * 0.55:
                    continue
                if float(w * h) > page_area * 0.18:
                    continue
                if area / float(max(1, w * h)) < 0.30:
                    continue

                component = (labels[y:y + h, x:x + w] == index).astype(np.uint8) * 255
                contours, _ = cv2.findContours(
                    component, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE
                )
                if not contours:
                    continue
                filled = np.zeros_like(component)
                cv2.drawContours(filled, contours, -1, 255, thickness=cv2.FILLED)
                glyphs = _collect_inside_glyphs(
                    filled, x, y, w, h, glyph_labels, glyph_stats
                )
                if len(glyphs) < 4:
                    continue
                gx0 = min(g[0] for g in glyphs)
                gy0 = min(g[1] for g in glyphs)
                gx1 = max(g[0] + g[2] for g in glyphs)
                gy1 = max(g[1] + g[3] for g in glyphs)
                left = max(0, gx0 - padding)
                top = max(0, gy0 - padding)
                right = min(width, gx1 + padding)
                bottom = min(height, gy1 + padding)
                if right <= left or bottom <= top:
                    continue
                candidates.append((left, top, right - left, bottom - top, len(glyphs)))

    # Preferimos las cajas con mas trazos y eliminamos variantes del mismo globo
    candidates.sort(key=lambda region: (region[4], region[2] * region[3]), reverse=True)
    regions = []
    for candidate in candidates:
        if _is_duplicate_region(candidate, regions):
            continue
        regions.append(candidate[:4])
    regions.sort(key=lambda region: (region[1], region[0]))
    return regions


def _region_metrics(gray, dark, x, y, w, h):
    """Calcula brillo y proporcion de tinta oscura de una zona de la pagina."""
    crop_gray = gray[y:y + h, x:x + w]
    crop_dark = dark[y:y + h, x:x + w]
    return (
        float((crop_gray >= 240).mean()),
        float((crop_gray >= 220).mean()),
        float((crop_dark > 0).mean()),
        float(np.median(crop_gray)),
    )


def _count_region_glyphs(glyph_mask, x, y, w, h):
    """Cuenta trazos de texto dentro de una zona y devuelve su altura mediana."""
    crop = glyph_mask[y:y + h, x:x + w]
    count, _, stats, _ = cv2.connectedComponentsWithStats(
        (crop > 0).astype(np.uint8), connectivity=8
    )
    heights = [int(stats[i][3]) for i in range(1, count)]
    return max(0, count - 1), (float(np.median(heights)) if heights else 0.0)


def _bridge_metrics(gray, dark, first, second, width, height):
    """Mide el espacio blanco entre dos cajas candidatas a un mismo globo."""
    ax, ay, aw, ah = first[:4]
    bx, by, bw, bh = second[:4]
    inter_x0 = max(ax, bx)
    inter_y0 = max(ay, by)
    inter_x1 = min(ax + aw, bx + bw)
    inter_y1 = min(ay + ah, by + bh)
    if inter_x0 < inter_x1 and inter_y0 < inter_y1:
        return 1.0, 0.0
    if inter_x0 >= inter_x1:
        rx0 = max(0, min(ax + aw, bx + bw))
        rx1 = min(width, max(ax, bx))
        overlap_y0 = max(ay, by)
        overlap_y1 = min(ay + ah, by + bh)
        ry0 = max(0, overlap_y0 - 4) if overlap_y1 > overlap_y0 else max(0, min(ay, by))
        ry1 = min(height, overlap_y1 + 4) if overlap_y1 > overlap_y0 else min(height, max(ay + ah, by + bh))
    else:
        ry0 = max(0, min(ay + ah, by + bh))
        ry1 = min(height, max(ay, by))
        overlap_x0 = max(ax, bx)
        overlap_x1 = min(ax + aw, bx + bw)
        rx0 = max(0, overlap_x0 - 4) if overlap_x1 > overlap_x0 else max(0, min(ax, bx))
        rx1 = min(width, overlap_x1 + 4) if overlap_x1 > overlap_x0 else min(width, max(ax + aw, bx + bw))
    if rx1 <= rx0 or ry1 <= ry0:
        return 1.0, 0.0
    crop_gray = gray[ry0:ry1, rx0:rx1]
    crop_dark = dark[ry0:ry1, rx0:rx1]
    return float((crop_gray >= 220).mean()), float((crop_dark > 0).mean())


def _detect_clustered_text_regions(gray, dark):
    """
    Respaldo para paginas sin globos blancos: agrupa trazos de texto oscuros.

    Solo se usa si la deteccion de globos no encontro regiones. Agrupa los
    trazos con una dilatacion proporcional al ancho de pagina y fusiona bloques
    cercanos unidos por una zona mayoritariamente blanca para no partir un
    mismo bloque de texto en varias regiones.

    @param gray imagen en escala de grises (numpy array)
    @param dark imagen binaria con los pixeles oscuros en blanco
    @return lista de tuplas (x, y, width, height)
    """
    height, width = gray.shape[:2]
    page_area = float(width * height)
    glyph_mask = _glyph_mask(gray, dark)
    if not glyph_mask.any():
        return []

    kernel_size = _odd_size(round(width * 0.010))
    dilated = cv2.dilate(
        glyph_mask, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (kernel_size, kernel_size))
    )
    label_count, _, stats, _ = cv2.connectedComponentsWithStats(
        (dilated > 0).astype(np.uint8), connectivity=8
    )
    blocks = []
    for index in range(1, label_count):
        bx, by, bw, bh, _ = (int(value) for value in stats[index])
        crop = glyph_mask[by:by + bh, bx:bx + bw]
        ys, xs = np.nonzero(crop)
        if len(xs) == 0:
            continue
        x0 = bx + int(xs.min())
        x1 = bx + int(xs.max()) + 1
        y0 = by + int(ys.min())
        y1 = by + int(ys.max()) + 1
        bw = x1 - x0
        bh = y1 - y0
        if bw * bh < 80 or bw * bh > page_area * 0.12:
            continue
        glyphs, median_height = _count_region_glyphs(glyph_mask, x0, y0, bw, bh)
        if glyphs < 1:
            continue
        wr240, wr220, dark_ratio, median_gray = _region_metrics(
            gray, dark, x0, y0, bw, bh
        )
        if wr220 < 0.40 or dark_ratio > 0.45 or median_gray < 200:
            continue
        blocks.append([
            x0, y0, bw, bh, glyphs, median_height,
            wr240, wr220, dark_ratio, median_gray,
        ])

    max_gap = int(round(width * 0.045))
    changed = True
    while changed:
        changed = False
        best_pair = None
        best_score = None
        for i in range(len(blocks)):
            for j in range(i + 1, len(blocks)):
                first = blocks[i]
                second = blocks[j]
                gap_x = max(second[0] - (first[0] + first[2]), first[0] - (second[0] + second[2]), 0)
                gap_y = max(second[1] - (first[1] + first[3]), first[1] - (second[1] + second[3]), 0)
                if gap_x > max_gap or gap_y > max_gap:
                    continue
                max_height = max(first[5], second[5], 6.0)
                allowed = min(max_gap, max(14, int(round(max_height * 1.6))))
                if gap_x > allowed or gap_y > allowed:
                    continue
                nx0 = min(first[0], second[0])
                ny0 = min(first[1], second[1])
                nx1 = max(first[0] + first[2], second[0] + second[2])
                ny1 = max(first[1] + first[3], second[1] + second[3])
                nw = nx1 - nx0
                nh = ny1 - ny0
                if nw * nh > page_area * 0.085 or nw > width * 0.58 or nh > height * 0.52:
                    continue
                wr240, wr220, dark_ratio, median_gray = _region_metrics(
                    gray, dark, nx0, ny0, nw, nh
                )
                if wr220 < 0.70 or dark_ratio > 0.32 or median_gray < 232:
                    continue
                bridge_white, bridge_dark = _bridge_metrics(
                    gray, dark, first, second, width, height
                )
                if bridge_white < 0.60 or bridge_dark > 0.18:
                    continue
                total = first[4] + second[4]
                merged_height = (
                    first[5] * first[4] + second[5] * second[4]
                ) / float(max(1, total))
                score = (gap_x + gap_y) / max(max_height, 1.0)
                if best_pair is None or score < best_score:
                    best_pair = (i, j, [
                        nx0, ny0, nw, nh, total, merged_height,
                        wr240, wr220, dark_ratio, median_gray,
                    ])
                    best_score = score
        if best_pair is not None:
            i, j, merged = best_pair
            blocks[i] = merged
            blocks.pop(j)
            changed = True

    regions = []
    for x, y, w, h, glyphs, median_height, wr240, wr220, dark_ratio, median_gray in blocks:
        if glyphs < 4 or w * h < 500 or w * h > page_area * 0.085:
            continue
        if wr220 < 0.72 or dark_ratio > 0.32 or median_gray < 235:
            continue
        if w * h / float(glyphs) > 3000:
            continue
        regions.append((x, y, w, h))
    regions.sort(key=lambda region: (region[1], region[0]))
    return regions[:12]


def detect_text_regions(image_bytes):
    """
    Detecta regiones candidatas a contener texto en una pagina de manga.

    Primero busca globos blancos cerrados con texto en su interior (caso
    habitual del manga). Si no encuentra ninguno, agrupa trazos de texto
    oscuros con filtros estrictos. Nunca devuelve la pagina completa como
    unica region para evitar que el inpainting borre toda la imagen.

    @param image_bytes bytes de la imagen
    @return lista de tuplas (x, y, width, height) con las regiones detectadas
    @throws OcrError si la imagen no se puede decodificar
    @throws OcrUnavailableError si OpenCV no esta instalado
    """
    if cv2 is None or np is None:
        raise OcrUnavailableError(
            "se requiere OpenCV (opencv-python-headless) para detectar globos de texto"
        )
    try:
        array = np.frombuffer(image_bytes, np.uint8)
        gray = cv2.imdecode(array, cv2.IMREAD_GRAYSCALE)
    except Exception as exc:
        raise OcrError("no se pudo decodificar la imagen: %s" % exc)
    if gray is None:
        raise OcrError("no se pudo decodificar la imagen")

    dark = cv2.threshold(
        gray, 0, 255, cv2.THRESH_BINARY_INV | cv2.THRESH_OTSU
    )[1]
    regions = _detect_bubble_regions(gray, dark)
    if not regions:
        regions = _detect_clustered_text_regions(gray, dark)
    logger.info("Regiones de texto detectadas: %d", len(regions))
    return regions


class JapaneseOcrEngine:
    """Motor de OCR japones basado en manga-ocr."""

    def __init__(self):
        # El modelo se carga de forma perezosa en la primera deteccion
        self._model = None

    def is_available(self):
        """Indica si manga-ocr esta instalado en el entorno."""
        return _module_installed("manga_ocr") and Image is not None

    def _ensure_model(self):
        """Carga el modelo manga-ocr la primera vez que se necesita."""
        if self._model is not None:
            return
        if not self.is_available():
            raise OcrUnavailableError(
                "manga-ocr no esta instalado; ejecute MangaOcrInstaller o instale las dependencias"
            )
        try:
            from manga_ocr import MangaOcr  # Import perezoso del modelo pesado
            logger.info("Cargando modelo manga-ocr...")
            self._model = MangaOcr()
        except Exception as exc:
            raise OcrUnavailableError("no se pudo cargar manga-ocr: %s" % exc)

    def detect(self, image_bytes):
        """
        Detecta globos con texto japones en la imagen.

        @param image_bytes bytes de la imagen de la pagina
        @return lista de dicts {id, text, x, y, width, height}
        """
        self._ensure_model()
        regions = detect_text_regions(image_bytes)

        try:
            page = Image.open(io.BytesIO(image_bytes)).convert("RGB")
            page.load()
        except Exception as exc:
            raise OcrError("no se pudo abrir la imagen: %s" % exc)

        if not regions:
            logger.info("No se detectaron globos con texto en la pagina")
            return []

        bubbles = []
        for (x, y, w, h) in regions:
            # Recortamos la region detectada para pasarla al modelo
            crop = page.crop((x, y, x + w, y + h))
            try:
                text = self._model(crop)
            except Exception as exc:
                logger.warning("manga-ocr fallo en region %s: %s", (x, y, w, h), exc)
                continue
            text = (text or "").strip()
            if not text:
                continue
            bubbles.append({
                "id": str(len(bubbles) + 1),
                "text": text,
                "x": int(x),
                "y": int(y),
                "width": int(w),
                "height": int(h),
            })
        return bubbles


class KoreanOcrEngine:
    """Motor de OCR coreano basado en PaddleOCR."""

    def __init__(self):
        # El modelo se carga de forma perezosa en la primera deteccion
        self._model = None

    def is_available(self):
        """Indica si PaddleOCR y numpy estan instalados en el entorno."""
        return _module_installed("paddleocr") and np is not None and Image is not None

    def _ensure_model(self):
        """Carga el modelo PaddleOCR la primera vez que se necesita."""
        if self._model is not None:
            return
        if not self.is_available():
            raise OcrUnavailableError(
                "PaddleOCR no esta instalado; ejecute PaddleOcrInstaller o instale las dependencias"
            )
        try:
            from paddleocr import PaddleOCR  # Import perezoso del modelo pesado
        except Exception as exc:
            raise OcrUnavailableError("no se pudo cargar PaddleOCR: %s" % exc)
        logger.info("Cargando modelo PaddleOCR (coreano)...")
        # Desactivamos MKLDNN para evitar fallos de inferencia en CPU sin AVX
        try:
            self._model = PaddleOCR(
                lang="korean",
                use_textline_orientation=True,
                enable_mkldnn=False,
            )
        except TypeError:
            # Versiones antiguas no aceptan use_textline_orientation ni enable_mkldnn
            try:
                self._model = PaddleOCR(
                    lang="korean",
                    use_angle_cls=True,
                    enable_mkldnn=False,
                )
            except TypeError:
                try:
                    self._model = PaddleOCR(lang="korean", use_angle_cls=True)
                except Exception as exc:
                    raise OcrUnavailableError("no se pudo cargar PaddleOCR: %s" % exc)
            except Exception as exc:
                raise OcrUnavailableError("no se pudo cargar PaddleOCR: %s" % exc)
        except Exception as exc:
            raise OcrUnavailableError("no se pudo cargar PaddleOCR: %s" % exc)

    @staticmethod
    def _parse_result(result):
        """Normaliza los distintos formatos de salida de PaddleOCR."""
        lines = []
        if not result:
            return lines
        for page in result:
            if not page:
                continue
            # Formato nuevo: dict con rec_texts / dt_polys
            if isinstance(page, dict):
                texts = page.get("rec_texts") or page.get("rec_text") or []
                boxes = page.get("dt_polys") or page.get("rec_polys") or []
                for box, text in zip(boxes, texts):
                    lines.append((box, text))
                continue
            # Formato clasico: lista de [box, (text, score)]
            for item in page:
                try:
                    box = item[0]
                    text = item[1][0] if isinstance(item[1], (list, tuple)) else item[1]
                    lines.append((box, text))
                except (IndexError, TypeError):
                    continue
        return lines

    def detect(self, image_bytes):
        """
        Detecta lineas de texto coreano y las agrupa en globos.

        @param image_bytes bytes de la imagen de la pagina
        @return lista de dicts {id, text, x, y, width, height}
        """
        self._ensure_model()
        try:
            image = Image.open(io.BytesIO(image_bytes)).convert("RGB")
            array = np.array(image)
        except Exception as exc:
            raise OcrError("no se pudo abrir la imagen: %s" % exc)

        try:
            result = self._model.ocr(array)
        except Exception as exc:
            raise OcrError("PaddleOCR fallo al procesar la pagina: %s" % exc)

        bubbles = []
        page_height, page_width = array.shape[:2]
        for box, text in self._parse_result(result):
            text = (text or "").strip() if isinstance(text, str) else ""
            if not text:
                continue
            try:
                xs = [float(point[0]) for point in box]
                ys = [float(point[1]) for point in box]
            except (TypeError, ValueError, IndexError):
                continue
            # Recortamos la caja a los limites reales de la imagen
            x0 = max(0.0, min(float(page_width), min(xs)))
            y0 = max(0.0, min(float(page_height), min(ys)))
            x1 = max(0.0, min(float(page_width), max(xs)))
            y1 = max(0.0, min(float(page_height), max(ys)))
            if x1 <= x0 or y1 <= y0:
                continue
            # Descartamos cajas desproporcionadas que no representan una linea de texto
            if (x1 - x0) * (y1 - y0) > page_width * page_height * 0.25:
                continue
            bubbles.append({
                "id": str(len(bubbles) + 1),
                "text": text,
                "x": int(round(x0)),
                "y": int(round(y0)),
                "width": int(round(x1 - x0)),
                "height": int(round(y1 - y0)),
            })
        return bubbles


def create_engine(language):
    """
    Crea el motor de OCR adecuado para el idioma indicado.

    @param language codigo de idioma: "ja" o "ko"
    @return instancia de motor con metodos is_available() y detect(bytes)
    @throws ValueError si el idioma no esta soportado
    """
    if language == "ja":
        return JapaneseOcrEngine()
    if language == "ko":
        return KoreanOcrEngine()
    raise ValueError("idioma de OCR no soportado: %s" % language)
