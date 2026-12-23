"""
Microservidor Flask local de MangaTL: OCR e inpainting.

Solo acepta peticiones desde localhost. Es iniciado y detenido por la
aplicacion Java de escritorio; no debe exponerse a la red.

Endpoints:
    GET  /health          -> estado del servidor y motores disponibles
    POST /ocr/japanese    -> OCR japones (manga-ocr) sobre imagen base64
    POST /ocr/korean      -> OCR coreano (PaddleOCR) sobre imagen base64
    POST /inpaint         -> borra el texto de los globos indicados
"""

import base64  # Decodificacion/codificacion de imagenes en base64
import binascii  # Deteccion de base64 invalido
import logging  # Registro de eventos del servidor
import os  # Lectura de variables de entorno (puerto)

from flask import Flask, jsonify, request

import inpainting  # Servicio de inpainting (OpenCV/Pillow/PNG puro)
import ocr_engine  # Motores de OCR japones y coreano

# Logger del modulo
logger = logging.getLogger(__name__)

# Direcciones consideradas locales (IPv4 e IPv6 loopback)
_LOCAL_ADDRESSES = ("127.0.0.1", "::1", "::ffff:127.0.0.1")

# Tamano maximo aceptado para una peticion (50 MB)
_MAX_CONTENT_LENGTH = 50 * 1024 * 1024


def _error(message, status):
    """Construye una respuesta JSON de error con el codigo HTTP indicado."""
    return jsonify({"error": message}), status


def _decode_image_field(payload):
    """
    Extrae y valida el campo 'image' en base64 de un cuerpo JSON.

    @param payload dict con el JSON de la peticion
    @return bytes de la imagen decodificada
    @throws ValueError si el campo falta o no es base64 valido
    """
    image_value = payload.get("image")
    if not isinstance(image_value, str) or not image_value.strip():
        raise ValueError("el campo 'image' es obligatorio y debe ser base64")
    # Aceptamos prefijos data URL del tipo data:image/png;base64,...
    if image_value.startswith("data:") and "," in image_value:
        image_value = image_value.split(",", 1)[1]
    try:
        data = base64.b64decode(image_value, validate=True)
    except (binascii.Error, ValueError):
        raise ValueError("el campo 'image' no es base64 valido")
    if not data:
        raise ValueError("la imagen decodificada esta vacia")
    return data


def _validate_bubbles_field(payload):
    """Valida que 'bubbles' sea una lista de objetos con coordenadas numericas."""
    bubbles = payload.get("bubbles", [])
    if not isinstance(bubbles, list):
        raise ValueError("el campo 'bubbles' debe ser una lista")
    for bubble in bubbles:
        if not isinstance(bubble, dict):
            raise ValueError("cada globo debe ser un objeto JSON")
        for key in ("x", "y", "width", "height"):
            value = bubble.get(key)
            if not isinstance(value, (int, float)) or isinstance(value, bool):
                raise ValueError("cada globo requiere '%s' numerico" % key)
    return bubbles


def _validate_masks_field(payload):
    """Valida que 'masks' opcional sea una lista de mascaras con geometria numerica."""
    masks = payload.get("masks", [])
    if masks is None:
        return []
    if not isinstance(masks, list):
        raise ValueError("el campo 'masks' debe ser una lista")
    for mask in masks:
        if not isinstance(mask, dict):
            raise ValueError("cada mascara debe ser un objeto JSON")
        kind = str(mask.get("type", "rect")).strip().lower()
        if kind == "rect":
            for key in ("x", "y", "width", "height"):
                value = mask.get(key)
                if isinstance(value, bool) or not isinstance(value, (int, float)):
                    raise ValueError("la mascara rectangular requiere '%s' numerico" % key)
            if mask["width"] <= 0 or mask["height"] <= 0:
                raise ValueError("width y height de la mascara deben ser mayores que cero")
        elif kind in ("polygon", "brush"):
            points = mask.get("points")
            minimum = 3 if kind == "polygon" else 1
            if not isinstance(points, list) or len(points) < minimum:
                raise ValueError("la mascara '%s' requiere al menos %d puntos" % (kind, minimum))
            for point in points:
                if isinstance(point, dict):
                    coords = (point.get("x"), point.get("y"))
                elif isinstance(point, (list, tuple)) and len(point) >= 2:
                    coords = (point[0], point[1])
                else:
                    raise ValueError("cada punto de mascara debe ser [x, y] o {x, y}")
                for value in coords:
                    if isinstance(value, bool) or not isinstance(value, (int, float)):
                        raise ValueError("las coordenadas de mascara deben ser numericas")
            if kind == "brush":
                radius = mask.get("radius", 6)
                if isinstance(radius, bool) or not isinstance(radius, (int, float)) or radius <= 0:
                    raise ValueError("el radio de la mascara debe ser numerico y mayor que cero")
        else:
            raise ValueError("tipo de mascara no soportado: %s" % kind)
    return masks


def create_app(engines=None, inpaint_func=None):
    """
    Crea la aplicacion Flask con sus dependencias inyectables.

    @param engines dict opcional con motores OCR por idioma ("ja", "ko")
    @param inpaint_func funcion opcional (image_bytes, bubbles) -> bytes
    @return instancia Flask configurada
    """
    app = Flask(__name__)
    app.config["MAX_CONTENT_LENGTH"] = _MAX_CONTENT_LENGTH
    app.config["JSON_AS_ASCII"] = False

    # Motores OCR: los inyectados (tests) tienen prioridad sobre los reales
    engine_map = dict(engines) if engines else {}
    inpaint_impl = inpaint_func if inpaint_func is not None else inpainting.inpaint

    def get_engine(language):
        """Obtiene (o crea de forma perezosa) el motor OCR de un idioma."""
        if language not in engine_map:
            engine_map[language] = ocr_engine.create_engine(language)
        return engine_map[language]

    def engine_available(language):
        """Comprueba si el motor de un idioma esta disponible sin lanzar errores."""
        try:
            engine = get_engine(language)
            is_available = getattr(engine, "is_available", None)
            return bool(is_available()) if callable(is_available) else True
        except Exception:
            return False

    def is_local_request():
        """Devuelve True solo si la peticion proviene de loopback."""
        remote = request.remote_addr or ""
        return remote in _LOCAL_ADDRESSES

    @app.before_request
    def enforce_localhost():
        """Rechaza con 403 cualquier peticion que no venga de localhost."""
        if not is_local_request():
            logger.warning("Peticion rechazada desde %s a %s", request.remote_addr, request.path)
            return _error("solo se aceptan peticiones desde localhost", 403)
        return None

    @app.errorhandler(413)
    def payload_too_large(_error_obj):
        """Devuelve JSON claro cuando la imagen supera el limite permitido."""
        return _error("la peticion excede el tamano maximo permitido", 413)

    @app.errorhandler(404)
    def not_found(_error_obj):
        """Devuelve JSON claro para rutas inexistentes."""
        return _error("ruta no encontrada", 404)

    @app.errorhandler(405)
    def method_not_allowed(_error_obj):
        """Devuelve JSON claro para metodos HTTP no permitidos."""
        return _error("metodo no permitido", 405)

    @app.route("/health", methods=["GET"])
    def health():
        """Informa que el servidor esta vivo y que motores estan disponibles."""
        payload = {
            "status": "ok",
            "engines": {
                "japanese": engine_available("ja"),
                "korean": engine_available("ko"),
                "inpainting": bool(inpainting.is_available()),
            },
        }
        return jsonify(payload), 200

    def handle_ocr(language):
        """Flujo comun de los endpoints de OCR (validacion + motor + respuesta)."""
        payload = request.get_json(silent=True)
        if not isinstance(payload, dict):
            return _error("se esperaba un cuerpo JSON", 400)
        try:
            image_bytes = _decode_image_field(payload)
        except ValueError as exc:
            return _error(str(exc), 400)

        try:
            engine = get_engine(language)
            is_available = getattr(engine, "is_available", None)
            if callable(is_available) and not is_available():
                return _error("motor de OCR no disponible para el idioma '%s'" % language, 503)
            bubbles = engine.detect(image_bytes)
        except ocr_engine.OcrUnavailableError as exc:
            logger.warning("OCR no disponible (%s): %s", language, exc)
            return _error(str(exc), 503)
        except ocr_engine.OcrError as exc:
            logger.error("Error de OCR (%s): %s", language, exc)
            return _error(str(exc), 500)
        except ValueError as exc:
            logger.warning("Idioma de OCR invalido: %s", exc)
            return _error(str(exc), 400)
        except Exception:
            logger.exception("Error inesperado en OCR (%s)", language)
            return _error("error interno durante el OCR", 500)

        # Normalizamos cada globo para garantizar el contrato de salida
        normalized = []
        for index, bubble in enumerate(bubbles or []):
            normalized.append({
                "id": str(bubble.get("id", index + 1)),
                "text": str(bubble.get("text", "")),
                "x": int(round(float(bubble.get("x", 0)))),
                "y": int(round(float(bubble.get("y", 0)))),
                "width": int(round(float(bubble.get("width", 0)))),
                "height": int(round(float(bubble.get("height", 0)))),
            })
        return jsonify({"bubbles": normalized}), 200

    @app.route("/ocr/japanese", methods=["POST"])
    def ocr_japanese():
        """Ejecuta OCR japones sobre la imagen base64 recibida."""
        return handle_ocr("ja")

    @app.route("/ocr/korean", methods=["POST"])
    def ocr_korean():
        """Ejecuta OCR coreano sobre la imagen base64 recibida."""
        return handle_ocr("ko")

    @app.route("/inpaint", methods=["POST"])
    def inpaint():
        """Borra el texto de los globos indicados y devuelve la imagen PNG base64."""
        payload = request.get_json(silent=True)
        if not isinstance(payload, dict):
            return _error("se esperaba un cuerpo JSON", 400)
        try:
            image_bytes = _decode_image_field(payload)
            bubbles = _validate_bubbles_field(payload)
            masks = _validate_masks_field(payload)
        except ValueError as exc:
            return _error(str(exc), 400)

        try:
            if masks:
                cleaned = inpaint_impl(image_bytes, bubbles, masks=masks)
            else:
                cleaned = inpaint_impl(image_bytes, bubbles)
        except inpainting.InpaintUnavailableError as exc:
            logger.warning("Inpainting no disponible: %s", exc)
            return _error(str(exc), 503)
        except inpainting.InpaintError as exc:
            logger.warning("Datos invalidos de inpainting: %s", exc)
            return _error(str(exc), 400)
        except Exception:
            logger.exception("Error inesperado en inpainting")
            return _error("error interno durante el inpainting", 500)

        encoded = base64.b64encode(cleaned).decode("ascii")
        return jsonify({"image": encoded}), 200

    return app


# Instancia por defecto para ejecutar con: python app.py
app = create_app()


if __name__ == "__main__":
    # Configuramos logging basico para ver eventos en consola
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    # El puerto puede cambiarse por variable de entorno; por defecto 5000
    port = int(os.environ.get("MANGATL_FLASK_PORT", "5000"))
    # Escucha unicamente en loopback por diseno
    app.run(host="127.0.0.1", port=port)
