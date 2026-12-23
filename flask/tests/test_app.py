"""
Pruebas del microservidor Flask de MangaTL.

Ejecutar desde la carpeta flask/:
    venv/Scripts/python.exe -m unittest discover -s tests -v
"""

import base64  # Codificacion de imagenes para las peticiones de prueba
import os  # Manipulacion de rutas para importar los modulos del proyecto
import sys  # Ajuste de sys.path
import unittest  # Framework de pruebas de la libreria estandar

# Aseguramos que la carpeta flask/ este en sys.path al ejecutar desde tests/
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import _png  # Utilidades PNG en Python puro (tambien usadas por el respaldo de inpainting)
import inpainting  # Excepciones y funciones del servicio de inpainting
import ocr_engine  # Excepciones del motor de OCR
from app import create_app  # Fabrica de la aplicacion Flask


def _solid_png(width, height, rgb):
    """Genera un PNG de color solido usando el codificador puro."""
    pixels = bytearray(bytes(rgb) * (width * height))
    return _png.encode_png(width, height, 3, pixels)


def _b64(data):
    """Codifica bytes como cadena base64 ASCII."""
    return base64.b64encode(data).decode("ascii")


def _draw_rect(pixels, width, x0, y0, x1, y1, rgb):
    """Pinta un rectangulo solido en un buffer RGB de Python puro."""
    row = bytes(rgb) * max(0, x1 - x0)
    for y in range(y0, y1):
        start = (y * width + x0) * 3
        pixels[start:start + len(row)] = row


def _draw_ellipse(pixels, width, height, cx, cy, rx, ry, rgb):
    """Pinta una elipse solida en un buffer RGB de Python puro."""
    for y in range(max(0, cy - ry), min(height, cy + ry + 1)):
        for x in range(max(0, cx - rx), min(width, cx + rx + 1)):
            dx = (x - cx) / float(rx)
            dy = (y - cy) / float(ry)
            if dx * dx + dy * dy <= 1.0:
                start = (y * width + x) * 3
                pixels[start:start + 3] = bytes(rgb)


def _bubble_page_png():
    """Crea una pagina sintetica con un globo blanco, texto y una mancha oscura."""
    width, height = 300, 300
    pixels = bytearray(bytes((255, 255, 255)) * (width * height))
    # Mancha negra grande que simula dibujo/ropa: no debe confundirse con texto
    _draw_rect(pixels, width, 15, 15, 75, 110, (0, 0, 0))
    # Globo: elipse negra exterior y elipse blanca interior (contorno cerrado)
    _draw_ellipse(pixels, width, height, 150, 150, 60, 75, (0, 0, 0))
    _draw_ellipse(pixels, width, height, 150, 150, 52, 67, (255, 255, 255))
    # Trazos de texto simulados dentro del globo
    for row in range(3):
        for column in range(2):
            x0 = 132 + column * 18
            y0 = 110 + row * 28
            _draw_rect(pixels, width, x0, y0, x0 + 9, y0 + 16, (0, 0, 0))
            _draw_rect(pixels, width, x0 + 2, y0 + 4, x0 + 7, y0 + 8, (255, 255, 255))
    return _png.encode_png(width, height, 3, pixels)


def _draw_glyph(pixels, width, x0, y0):
    """Dibuja un trazo de texto simulado con un hueco blanco interior."""
    _draw_rect(pixels, width, x0, y0, x0 + 10, y0 + 18, (0, 0, 0))
    _draw_rect(pixels, width, x0 + 3, y0 + 5, x0 + 7, y0 + 13, (255, 255, 255))


def _two_column_bubble_png():
    """Crea una pagina con un globo y dos columnas de texto vertical."""
    width, height = 400, 400
    pixels = bytearray(bytes((255, 255, 255)) * (width * height))
    _draw_ellipse(pixels, width, height, 200, 200, 70, 95, (0, 0, 0))
    _draw_ellipse(pixels, width, height, 200, 200, 60, 85, (255, 255, 255))
    # Dos columnas verticales dentro del mismo globo
    for row in range(3):
        for column in range(2):
            _draw_glyph(pixels, width, 166 + column * 38, 135 + row * 34)
    return _png.encode_png(width, height, 3, pixels)


def _artwork_page_png():
    """Crea una pagina solo con dibujo: manchas y lineas largas sin texto."""
    width, height = 320, 320
    pixels = bytearray(bytes((255, 255, 255)) * (width * height))
    # Silueta y lineas largas que el filtro de trazos debe descartar
    _draw_rect(pixels, width, 40, 40, 150, 170, (0, 0, 0))
    _draw_ellipse(pixels, width, height, 215, 120, 60, 45, (30, 30, 30))
    for offset in range(4):
        _draw_rect(pixels, width, 20, 220 + offset * 14, 300, 224 + offset * 14, (0, 0, 0))
    return _png.encode_png(width, height, 3, pixels)


class FakeEngine:
    """Motor OCR falso para pruebas: devuelve globos fijos o lanza errores."""

    def __init__(self, bubbles=None, available=True, error=None):
        # Configuracion del comportamiento simulado
        self.bubbles = bubbles or []
        self.available = available
        self.error = error
        self.received = None

    def is_available(self):
        """Simula la disponibilidad del motor."""
        return self.available

    def detect(self, image_bytes):
        """Guarda la imagen recibida y devuelve los globos configurados."""
        self.received = image_bytes
        if self.error is not None:
            raise self.error
        return self.bubbles


class FlaskApiTest(unittest.TestCase):
    """Pruebas de integracion de los endpoints HTTP."""

    def setUp(self):
        # Creamos la app con motores falsos y el inpainting real (PNG puro)
        self.ja_engine = FakeEngine([
            {"id": "1", "text": "日本語", "x": 10, "y": 20, "width": 100, "height": 50},
        ])
        self.ko_engine = FakeEngine([
            {"id": "7", "text": "한국어", "x": 15, "y": 25, "width": 110, "height": 55},
        ])
        self.app = create_app(engines={"ja": self.ja_engine, "ko": self.ko_engine})
        self.client = self.app.test_client()
        self.png = _solid_png(20, 20, (0, 0, 255))
        self.png_b64 = _b64(self.png)

    def test_health_ok(self):
        """GET /health devuelve 200 con estado ok y disponibilidad de motores."""
        response = self.client.get("/health")
        self.assertEqual(response.status_code, 200)
        data = response.get_json()
        self.assertEqual(data["status"], "ok")
        self.assertTrue(data["engines"]["japanese"])
        self.assertTrue(data["engines"]["korean"])
        self.assertTrue(data["engines"]["inpainting"])

    def test_health_reflects_unavailable_engine(self):
        """GET /health informa false cuando un motor no esta disponible."""
        self.ko_engine.available = False
        data = self.client.get("/health").get_json()
        self.assertTrue(data["engines"]["japanese"])
        self.assertFalse(data["engines"]["korean"])

    def test_ocr_japanese_ok(self):
        """POST /ocr/japanese devuelve los globos normalizados del motor."""
        response = self.client.post("/ocr/japanese", json={"image": self.png_b64})
        self.assertEqual(response.status_code, 200)
        bubbles = response.get_json()["bubbles"]
        self.assertEqual(len(bubbles), 1)
        self.assertEqual(bubbles[0]["text"], "日本語")
        self.assertEqual(bubbles[0]["x"], 10)
        self.assertEqual(self.ja_engine.received, self.png)

    def test_ocr_korean_ok(self):
        """POST /ocr/korean usa el motor coreano y respeta el contrato."""
        response = self.client.post("/ocr/korean", json={"image": self.png_b64})
        self.assertEqual(response.status_code, 200)
        bubbles = response.get_json()["bubbles"]
        self.assertEqual(bubbles[0]["id"], "7")
        self.assertEqual(bubbles[0]["text"], "한국어")

    def test_ocr_accepts_data_url_prefix(self):
        """El campo image acepta prefijos data:image/...;base64,"""
        payload = {"image": "data:image/png;base64," + self.png_b64}
        response = self.client.post("/ocr/japanese", json=payload)
        self.assertEqual(response.status_code, 200)

    def test_ocr_invalid_body_returns_400(self):
        """Un cuerpo no JSON o sin imagen devuelve 400 con JSON de error."""
        response = self.client.post("/ocr/japanese", data="no-json", content_type="application/json")
        self.assertEqual(response.status_code, 400)
        self.assertIn("error", response.get_json())

        response = self.client.post("/ocr/japanese", json={})
        self.assertEqual(response.status_code, 400)

    def test_ocr_invalid_base64_returns_400(self):
        """Base64 invalido devuelve 400 en lugar de 200 con error."""
        response = self.client.post("/ocr/japanese", json={"image": "%%%no-es-base64%%%"})
        self.assertEqual(response.status_code, 400)
        self.assertIn("error", response.get_json())

    def test_ocr_unavailable_engine_returns_503(self):
        """Motor no disponible devuelve 503."""
        engine = FakeEngine(available=False)
        app = create_app(engines={"ja": engine})
        response = app.test_client().post("/ocr/japanese", json={"image": self.png_b64})
        self.assertEqual(response.status_code, 503)
        self.assertIn("error", response.get_json())

    def test_ocr_engine_error_returns_500(self):
        """Un fallo del motor devuelve 500 con JSON de error."""
        engine = FakeEngine(error=ocr_engine.OcrError("fallo simulado"))
        app = create_app(engines={"ja": engine})
        response = app.test_client().post("/ocr/japanese", json={"image": self.png_b64})
        self.assertEqual(response.status_code, 500)

    def test_non_localhost_rejected(self):
        """Peticiones desde una IP no local reciben 403."""
        response = self.client.get("/health", environ_base={"REMOTE_ADDR": "10.0.0.5"})
        self.assertEqual(response.status_code, 403)
        self.assertIn("error", response.get_json())

    def test_inpaint_png_ok(self):
        """POST /inpaint borra el texto del globo y conserva el fondo exterior."""
        width, height = 30, 30
        pixels = bytearray(bytes((255, 255, 255)) * (width * height))
        # Un marco azul en la esquina debe sobrevivir al inpainting
        _draw_rect(pixels, width, 0, 0, 3, 3, (0, 0, 255))
        # Texto oscuro dentro de la zona del globo que debe desaparecer
        _draw_rect(pixels, width, 12, 12, 18, 18, (0, 0, 0))
        patterned = _png.encode_png(width, height, 3, pixels)
        payload = {
            "image": _b64(patterned),
            "bubbles": [{"id": "1", "x": 10, "y": 10, "width": 10, "height": 10}],
        }
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        width, height, channels, pixels = _png.decode_png(cleaned)
        self.assertEqual((width, height), (30, 30))
        # El centro del globo (incluyendo padding) debe quedar limpio (blanco)
        center = (15 * width + 15) * channels
        self.assertEqual(tuple(pixels[center:center + 3]), (255, 255, 255))
        # La esquina fuera del globo conserva el color original
        corner = (0 * width + 0) * channels
        self.assertEqual(tuple(pixels[corner:corner + 3]), (0, 0, 255))

    def test_inpaint_ignores_oversized_rect(self):
        """Una caja que cubre toda la imagen se ignora para no borrar la pagina."""
        payload = {
            "image": self.png_b64,
            "bubbles": [{"id": "1", "x": 0, "y": 0, "width": 20, "height": 20}],
        }
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        width, height, channels, pixels = _png.decode_png(cleaned)
        center = (10 * width + 10) * channels
        self.assertEqual(tuple(pixels[center:center + 3]), (0, 0, 255))

    def test_inpaint_without_bubbles_returns_image(self):
        """Sin globos, /inpaint devuelve una imagen valida sin cambios."""
        response = self.client.post("/inpaint", json={"image": self.png_b64, "bubbles": []})
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        self.assertEqual(_png.decode_png(cleaned)[:2], (20, 20))

    def test_inpaint_invalid_bubbles_returns_400(self):
        """Globos sin coordenadas numericas devuelven 400."""
        payload = {"image": self.png_b64, "bubbles": [{"x": "a", "y": 1, "width": 2, "height": 3}]}
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 400)

    def test_inpaint_unavailable_returns_503(self):
        """Si el motor de inpainting no puede procesar el formato devuelve 503."""
        def failing(_image, _bubbles):
            # Simula un entorno sin OpenCV/Pillow ante un JPEG
            raise inpainting.InpaintUnavailableError("formato no soportado")

        app = create_app(inpaint_func=failing)
        payload = {"image": self.png_b64, "bubbles": []}
        response = app.test_client().post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 503)

    def test_unknown_route_returns_json_404(self):
        """Rutas inexistentes devuelven 404 con cuerpo JSON."""
        response = self.client.get("/no-existe")
        self.assertEqual(response.status_code, 404)
        self.assertIn("error", response.get_json())

    def test_inpaint_optional_rect_mask_paints_selected_area(self):
        """Una mascara rectangular opcional limpia su zona sin tocar el resto."""
        width, height = 30, 30
        pixels = bytearray(bytes((255, 255, 255)) * (width * height))
        _draw_rect(pixels, width, 15, 15, 21, 21, (0, 0, 0))
        payload = {
            "image": _b64(_png.encode_png(width, height, 3, pixels)),
            "bubbles": [],
            "masks": [{"type": "rect", "x": 14, "y": 14, "width": 8, "height": 8}],
        }
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        width, height, channels, out = _png.decode_png(cleaned)
        center = (18 * width + 18) * channels
        self.assertEqual(tuple(out[center:center + 3]), (255, 255, 255))

    def test_inpaint_optional_polygon_mask_cleans_triangle(self):
        """Una mascara poligonal limpia los pixeles oscuros dentro del poligono."""
        width, height = 40, 40
        pixels = bytearray(bytes((255, 255, 255)) * (width * height))
        _draw_rect(pixels, width, 12, 10, 28, 26, (0, 0, 0))
        payload = {
            "image": _b64(_png.encode_png(width, height, 3, pixels)),
            "bubbles": [],
            "masks": [{"type": "polygon", "points": [[5, 5], [35, 5], [20, 35]]}],
        }
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        width, height, channels, out = _png.decode_png(cleaned)
        inside = (12 * width + 20) * channels
        outside = (35 * width + 2) * channels
        self.assertTrue(all(value >= 240 for value in out[inside:inside + 3]))
        self.assertEqual(tuple(out[outside:outside + 3]), (255, 255, 255))

    def test_inpaint_optional_brush_mask_cleans_stroke(self):
        """Una mascara brush limpia un trazo oscuro con el radio indicado."""
        width, height = 40, 40
        pixels = bytearray(bytes((255, 255, 255)) * (width * height))
        _draw_rect(pixels, width, 5, 18, 35, 23, (0, 0, 0))
        payload = {
            "image": _b64(_png.encode_png(width, height, 3, pixels)),
            "bubbles": [],
            "masks": [{"type": "brush", "points": [[5, 20], [35, 20]], "radius": 3}],
        }
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        width, height, channels, out = _png.decode_png(cleaned)
        on_stroke = (20 * width + 20) * channels
        far = (2 * width + 2) * channels
        self.assertTrue(all(value >= 240 for value in out[on_stroke:on_stroke + 3]))
        self.assertEqual(tuple(out[far:far + 3]), (255, 255, 255))

    def test_inpaint_invalid_masks_return_400(self):
        """Mascaras con estructura o coordenadas invalidas devuelven 400."""
        invalid_payloads = [
            {"image": self.png_b64, "bubbles": [], "masks": "no-lista"},
            {"image": self.png_b64, "bubbles": [], "masks": [{"type": "rect", "x": 0, "y": 0, "width": "a", "height": 2}]},
            {"image": self.png_b64, "bubbles": [], "masks": [{"type": "polygon", "points": [[0, 0], [1, 1]]}]},
            {"image": self.png_b64, "bubbles": [], "masks": [{"type": "desconocido"}]},
        ]
        for payload in invalid_payloads:
            response = self.client.post("/inpaint", json=payload)
            self.assertEqual(response.status_code, 400, payload)

    def test_inpaint_oversized_mask_is_ignored(self):
        """Una mascara que cubre mas del 60% de la pagina se ignora."""
        payload = {
            "image": self.png_b64,
            "bubbles": [],
            "masks": [{"type": "rect", "x": 0, "y": 0, "width": 20, "height": 20}],
        }
        response = self.client.post("/inpaint", json=payload)
        self.assertEqual(response.status_code, 200)
        cleaned = base64.b64decode(response.get_json()["image"])
        _, _, channels, pixels = _png.decode_png(cleaned)
        center = (10 * 20 + 10) * channels
        self.assertEqual(tuple(pixels[center:center + 3]), (0, 0, 255))


class PngUtilityTest(unittest.TestCase):
    """Pruebas del codificador/decodificador PNG puro."""

    def test_png_roundtrip_rgb(self):
        """Una imagen RGB codificada se decodifica con los mismos pixeles."""
        pixels = bytes([10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120])
        encoded = _png.encode_png(2, 2, 3, pixels)
        width, height, channels, decoded = _png.decode_png(encoded)
        self.assertEqual((width, height, channels), (2, 2, 3))
        self.assertEqual(bytes(decoded), pixels)

    def test_png_rejects_invalid_signature(self):
        """Una firma invalida produce PngError."""
        with self.assertRaises(_png.PngError):
            _png.decode_png(b"no-es-png")


    @unittest.skipUnless(
        ocr_engine.cv2 is not None and ocr_engine.np is not None,
        "requiere OpenCV y numpy para deteccion de regiones",
    )
    def test_detect_text_regions_finds_bubble_not_artwork(self):
        """La deteccion devuelve solo el globo con texto y no la mancha oscura."""
        regions = ocr_engine.detect_text_regions(_bubble_page_png())
        self.assertEqual(len(regions), 1)
        x, y, w, h = regions[0]
        self.assertGreaterEqual(x, 100)
        self.assertLessEqual(x + w, 205)
        self.assertGreaterEqual(y, 85)
        self.assertLessEqual(y + h, 220)
        # La region debe ser una fraccion del globo, nunca la pagina completa
        self.assertLess(w * h, 300 * 300 * 0.25)

    @unittest.skipUnless(
        ocr_engine.cv2 is not None and ocr_engine.np is not None,
        "requiere OpenCV y numpy para deteccion de regiones",
    )
    def test_detect_text_regions_blank_page_returns_empty(self):
        """Una pagina en blanco no debe devolver la imagen completa como region."""
        regions = ocr_engine.detect_text_regions(_solid_png(120, 120, (255, 255, 255)))
        self.assertEqual(regions, [])

    @unittest.skipUnless(
        ocr_engine.cv2 is not None and ocr_engine.np is not None,
        "requiere OpenCV y numpy para deteccion de regiones",
    )
    def test_detect_text_regions_merges_columns_of_same_bubble(self):
        """Las dos columnas de un mismo globo se devuelven como una sola region."""
        regions = ocr_engine.detect_text_regions(_two_column_bubble_png())
        self.assertEqual(len(regions), 1)
        x, y, w, h = regions[0]
        # La caja unica debe abarcar ambas columnas y no la pagina completa
        self.assertLessEqual(x, 166)
        self.assertGreaterEqual(x + w, 214)
        self.assertLessEqual(y, 135)
        self.assertGreaterEqual(y + h, 219)
        self.assertLess(w * h, 400 * 400 * 0.5)

    @unittest.skipUnless(
        ocr_engine.cv2 is not None and ocr_engine.np is not None,
        "requiere OpenCV y numpy para deteccion de regiones",
    )
    def test_detect_text_regions_rejects_artwork_only_page(self):
        """Manchas y lineas largas sin globos ni letras no generan regiones."""
        regions = ocr_engine.detect_text_regions(_artwork_page_png())
        self.assertEqual(regions, [])


if __name__ == "__main__":
    unittest.main()
