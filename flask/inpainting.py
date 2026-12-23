"""
Servicio de inpainting del microservidor Flask.

Borra el texto original dentro de los globos detectados. Usa OpenCV
(inpainting TELEA) cuando esta instalado; si no, usa Pillow para imagenes
generales; y como ultimo recurso usa un decodificador PNG en Python puro.
"""

import io  # Buffers en memoria para codificar/decodificar imagenes
import logging  # Registro de eventos del modulo
import math  # Validacion de coordenadas finitas

# Dependencias opcionales: el servidor funciona aun si no estan instaladas
try:
    import cv2  # OpenCV para inpainting de alta calidad
    import numpy as np  # Numpy requerido por OpenCV
except Exception:  # pragma: no cover - depende del entorno
    cv2 = None
    np = None

try:
    from PIL import Image, ImageDraw  # Pillow para imagenes generales (JPEG, PNG, etc.)
except Exception:  # pragma: no cover - depende del entorno
    Image = None
    ImageDraw = None

import _png  # Decodificador/codificador PNG en Python puro como ultimo respaldo

logger = logging.getLogger(__name__)


class InpaintError(ValueError):
    """Error lanzado cuando los datos de inpainting son invalidos."""


class InpaintUnavailableError(RuntimeError):
    """Error lanzado cuando no hay ningun motor capaz de procesar la imagen."""


def _normalize_rects(bubbles, padding):
    """Valida y convierte la lista de globos en rectangulos con margen."""
    rects = []
    if bubbles is None:
        return rects
    if not isinstance(bubbles, list):
        raise InpaintError("'bubbles' debe ser una lista")

    for bubble in bubbles:
        if not isinstance(bubble, dict):
            raise InpaintError("cada globo debe ser un objeto JSON")
        try:
            x = float(bubble["x"])
            y = float(bubble["y"])
            width = float(bubble["width"])
            height = float(bubble["height"])
        except (KeyError, TypeError, ValueError):
            raise InpaintError("cada globo requiere x, y, width y height numericos")
        if width <= 0 or height <= 0:
            raise InpaintError("width y height deben ser mayores que cero")
        # Aplicamos el margen para cubrir los bordes del texto
        rects.append((x - padding, y - padding, width + padding * 2, height + padding * 2))
    return rects


def _finite_number(value, label):
    """Convierte un valor a float finito o lanza InpaintError."""
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise InpaintError("'%s' debe ser numerico" % label)
    number = float(value)
    if not math.isfinite(number):
        raise InpaintError("'%s' debe ser un numero finito" % label)
    return number


def _normalize_masks(masks):
    """
    Valida mascaras opcionales de tipo rect, polygon o brush.

    @param masks lista de dicts de mascara o None
    @return lista normalizada de primitivas de mascara
    @throws InpaintError si la estructura o coordenadas son invalidas
    """
    normalized = []
    if masks is None:
        return normalized
    if not isinstance(masks, list):
        raise InpaintError("'masks' debe ser una lista")
    for mask in masks:
        if not isinstance(mask, dict):
            raise InpaintError("cada mascara debe ser un objeto JSON")
        kind = str(mask.get("type", "rect")).strip().lower()
        if kind == "rect":
            x = _finite_number(mask.get("x"), "x")
            y = _finite_number(mask.get("y"), "y")
            width = _finite_number(mask.get("width"), "width")
            height = _finite_number(mask.get("height"), "height")
            if width <= 0 or height <= 0:
                raise InpaintError("width y height de mascara deben ser mayores que cero")
            normalized.append({"kind": "rect", "x": x, "y": y, "w": width, "h": height})
        elif kind in ("polygon", "brush"):
            raw_points = mask.get("points")
            if not isinstance(raw_points, list) or len(raw_points) < (3 if kind == "polygon" else 1):
                raise InpaintError("la mascara '%s' requiere puntos validos" % kind)
            points = []
            for point in raw_points:
                if isinstance(point, dict):
                    px = _finite_number(point.get("x"), "x")
                    py = _finite_number(point.get("y"), "y")
                elif isinstance(point, (list, tuple)) and len(point) >= 2:
                    px = _finite_number(point[0], "x")
                    py = _finite_number(point[1], "y")
                else:
                    raise InpaintError("cada punto debe ser [x, y] o {x, y}")
                points.append((px, py))
            if kind == "polygon":
                normalized.append({"kind": "polygon", "points": points})
            else:
                radius = _finite_number(mask.get("radius", 6), "radius")
                if radius <= 0:
                    raise InpaintError("'radius' debe ser mayor que cero")
                normalized.append({"kind": "brush", "points": points, "radius": radius})
        else:
            raise InpaintError("tipo de mascara no soportado: %s" % kind)
    return normalized


def _mask_bbox(mask):
    """Devuelve la caja delimitadora (x, y, w, h) de una primitiva."""
    kind = mask.get("kind")
    if kind == "rect":
        return (mask["x"], mask["y"], mask["w"], mask["h"])
    points = mask.get("points", [])
    if not points:
        return (0, 0, 0, 0)
    xs = [p[0] for p in points]
    ys = [p[1] for p in points]
    pad = mask.get("radius", 0) if kind == "brush" else 0
    min_x = min(xs) - pad
    min_y = min(ys) - pad
    return (min_x, min_y, max(xs) + pad - min_x, max(ys) + pad - min_y)


def _clamp_and_filter_masks(masks, width, height):
    """Recorta mascaras a la imagen y descarta las que superan 60% del area."""
    page_area = float(width * height)
    result = []
    for mask in masks or []:
        bx, by, bw, bh = _mask_bbox(mask)
        if page_area > 0 and bw > 0 and bh > 0 and bw * bh > page_area * 0.60:
            logger.warning("Mascara de inpainting ignorada por ser demasiado grande: %s", mask)
            continue
        if mask.get("kind") == "rect":
            x0 = max(0.0, min(float(width), mask["x"]))
            y0 = max(0.0, min(float(height), mask["y"]))
            x1 = max(0.0, min(float(width), mask["x"] + mask["w"]))
            y1 = max(0.0, min(float(height), mask["y"] + mask["h"]))
            if x1 <= x0 or y1 <= y0:
                continue
            result.append({"kind": "rect", "x": x0, "y": y0, "w": x1 - x0, "h": y1 - y0})
        else:
            points = []
            for px, py in mask.get("points", []):
                # Descartamos puntos completamente fuera de la imagen; el resto se recorta
                cx = max(0.0, min(float(width - 1), float(px)))
                cy = max(0.0, min(float(height - 1), float(py)))
                points.append((cx, cy))
            if not points:
                continue
            if mask.get("kind") == "brush":
                result.append({"kind": "brush", "points": points,
                               "radius": max(1.0, float(mask.get("radius", 6)))})
            elif len(points) >= 3:
                result.append({"kind": "polygon", "points": points})
    return result


def _filter_oversized_rects(rects, width, height):
    """
    Descarta rectangulos que cubririan casi toda la imagen.

    Actua como red de seguridad ante coordenadas erroneas del OCR: un globo
    normal ocupa una fraccion pequena de la pagina. Si una caja supera el 60%
    del area se ignora para no borrar la imagen completa.

    @param rects lista de tuplas (x, y, width, height)
    @param width ancho de la imagen
    @param height alto de la imagen
    @return lista filtrada de rectangulos
    """
    page_area = float(width * height)
    if page_area <= 0:
        return rects
    filtered = []
    for rect in rects:
        _, _, w, h = rect
        if w * h > page_area * 0.60:
            logger.warning("Rectangulo de inpainting ignorado por ser demasiado grande: %s", rect)
            continue
        filtered.append(rect)
    return filtered


def _inpaint_with_cv2(image_bytes, rects, masks=None):
    """Aplica inpainting OpenCV TELEA sobre una mascara con rectangulos y mascaras."""
    # Decodificamos la imagen desde memoria
    array = np.frombuffer(image_bytes, np.uint8)
    img = cv2.imdecode(array, cv2.IMREAD_COLOR)
    if img is None:
        raise InpaintError("no se pudo decodificar la imagen con OpenCV")

    height, width = img.shape[:2]
    rects = _filter_oversized_rects(rects, width, height)
    masks = _clamp_and_filter_masks(masks, width, height)
    # Construimos la mascara de pixeles a reparar
    mask = np.zeros((height, width), np.uint8)
    for (x, y, w, h) in rects:
        x0 = max(0, int(round(x)))
        y0 = max(0, int(round(y)))
        x1 = min(width, int(round(x + w)))
        y1 = min(height, int(round(y + h)))
        if x1 > x0 and y1 > y0:
            mask[y0:y1, x0:x1] = 255
    for item in masks:
        if item["kind"] == "rect":
            x0 = max(0, int(round(item["x"])))
            y0 = max(0, int(round(item["y"])))
            x1 = min(width, int(round(item["x"] + item["w"])))
            y1 = min(height, int(round(item["y"] + item["h"])))
            if x1 > x0 and y1 > y0:
                mask[y0:y1, x0:x1] = 255
        elif item["kind"] == "polygon":
            points = np.array([[int(round(px)), int(round(py))] for px, py in item["points"]], np.int32)
            cv2.fillPoly(mask, [points], 255)
        elif item["kind"] == "brush":
            points = np.array([[int(round(px)), int(round(py))] for px, py in item["points"]], np.int32)
            radius = max(1, int(round(item.get("radius", 6))))
            if len(points) == 1:
                cv2.circle(mask, (int(points[0][0]), int(points[0][1])), radius, 255, -1)
            else:
                cv2.polylines(mask, [points], False, 255, thickness=radius * 2)
                for point in points:
                    cv2.circle(mask, (int(point[0]), int(point[1])), radius, 255, -1)

    # Aplicamos inpainting TELEA con radio pequeno para difuminar bordes
    cleaned = cv2.inpaint(img, mask, 3, cv2.INPAINT_TELEA)
    ok, encoded = cv2.imencode(".png", cleaned)
    if not ok:
        raise InpaintUnavailableError("OpenCV no pudo codificar la imagen resultante")
    return encoded.tobytes()


def _inpaint_with_pillow(image_bytes, rects, masks=None):
    """Cubre los rectangulos y mascaras con blanco usando Pillow."""
    try:
        image = Image.open(io.BytesIO(image_bytes))
        image.load()
    except Exception as exc:
        raise InpaintError("no se pudo decodificar la imagen: %s" % exc)

    # Convertimos a RGBA para conservar transparencia al cubrir con blanco
    rgba = image.convert("RGBA")
    rects = _filter_oversized_rects(rects, rgba.width, rgba.height)
    masks = _clamp_and_filter_masks(masks, rgba.width, rgba.height)
    draw = ImageDraw.Draw(rgba)
    for (x, y, w, h) in rects:
        draw.rounded_rectangle([x, y, x + w, y + h], radius=4, fill=(255, 255, 255, 255))
    for item in masks:
        if item["kind"] == "rect":
            draw.rectangle([item["x"], item["y"], item["x"] + item["w"], item["y"] + item["h"]],
                           fill=(255, 255, 255, 255))
        elif item["kind"] == "polygon":
            draw.polygon(list(item["points"]), fill=(255, 255, 255, 255))
        elif item["kind"] == "brush":
            points = list(item["points"])
            radius = max(1, int(round(item.get("radius", 6))))
            if len(points) == 1:
                x, y = points[0]
                draw.ellipse([x - radius, y - radius, x + radius, y + radius], fill=(255, 255, 255, 255))
            else:
                draw.line(points, fill=(255, 255, 255, 255), width=radius * 2, joint="curve")
                for x, y in points:
                    draw.ellipse([x - radius, y - radius, x + radius, y + radius], fill=(255, 255, 255, 255))

    out = io.BytesIO()
    rgba.save(out, format="PNG")
    return out.getvalue()


def is_available():
    """Indica si existe al menos un motor de inpainting (PNG puro siempre existe)."""
    # El respaldo PNG en Python puro siempre esta disponible
    return True


def inpaint(image_bytes, bubbles, padding=2, masks=None):
    """
    Borra el texto de los globos indicados y mascaras opcionales en la imagen.

    @param image_bytes bytes de la imagen original
    @param bubbles lista de dicts con x, y, width, height
    @param padding margen extra en pixeles alrededor de cada globo
    @param masks lista opcional de mascaras rect/polygon/brush
    @return bytes de la imagen PNG limpia
    @throws InpaintError si los datos de entrada son invalidos
    @throws InpaintUnavailableError si el formato no se puede procesar en este entorno
    """
    rects = _normalize_rects(bubbles, padding)
    normalized_masks = _normalize_masks(masks)

    # 1) OpenCV: mejor calidad si esta instalado
    if cv2 is not None and np is not None:
        try:
            return _inpaint_with_cv2(image_bytes, rects, normalized_masks)
        except InpaintError:
            raise
        except Exception as exc:
            logger.warning("OpenCV fallo al aplicar inpainting: %s", exc)

    # 2) Pillow: soporta cualquier formato que Pillow entienda
    if Image is not None:
        return _inpaint_with_pillow(image_bytes, rects, normalized_masks)

    # 3) Respaldo PNG en Python puro
    try:
        return _png.inpaint_png_white(image_bytes, rects, padding=0, masks=normalized_masks)
    except _png.PngError as exc:
        raise InpaintUnavailableError(
            "no hay OpenCV/Pillow instalados y la imagen no es un PNG soportado: %s" % exc
        )
