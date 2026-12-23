# Flask Component — OCR and Inpainting Microserver

Local Python Flask microserver. Runs inside the project's embedded Python
isolated from the user's system Python. Only accepts requests from localhost.
Started and managed by the Java app — not a public server.

## Endpoints

Offline JSON contract with base64 images (implemented in `flask/app.py` and
`app/src/main/java/com/mangatl/services/FlaskClient.java`).

### GET /health
Returns `200` with the server status and available engines:
```json
{ "status": "ok", "engines": { "japanese": true, "korean": false, "inpainting": true } }
```

### POST /ocr/japanese and POST /ocr/korean
Receives a base64 image and returns detected bubbles with text and coordinates.

Request:
```json
{ "image": "<base64>" }
```

Response:
```json
{
  "bubbles": [
    { "id": "1", "text": "日本語", "x": 10, "y": 20, "width": 100, "height": 50 }
  ]
}
```

Engines: `"ja"` (manga-ocr), `"ko"` (PaddleOCR PP-OCRv5). If the engine is not
installed, the endpoint returns `503` with a JSON error.

### POST /inpaint
Receives a base64 image and bubble coordinates, erases the original text and
returns the cleaned image encoded as base64 PNG.

Request:
```json
{
  "image": "<base64>",
  "bubbles": [
    { "id": "1", "x": 10, "y": 20, "width": 100, "height": 50 }
  ],
  "masks": [
    { "type": "rect", "x": 10, "y": 20, "width": 40, "height": 30 },
    { "type": "polygon", "points": [[10, 10], [50, 10], [30, 40]] },
    { "type": "brush", "points": [[20, 20], [30, 30]], "radius": 6 }
  ]
}
```

`masks` is optional; omitting it preserves the legacy `bubbles`-only contract.
Supported mask types are `rect`, `polygon` (3+ points) and `brush` (1+ points
with positive `radius`). Points may be `[x, y]` or `{"x": x, "y": y}`. Masks
are clamped to the image; bubbles and masks covering more than 60% of the page
area are ignored as a safety filter.

Response:
```json
{ "image": "<base64 PNG>" }
```

Inpainting backend order: OpenCV (`cv2.inpaint` TELEA) → Pillow → pure-Python
PNG codec (`flask/_png.py`). The fallback fills the bubble rectangles and masks
with white.

## Error responses
All errors return JSON `{"error": "<mensaje>"}` with a proper HTTP status:
`400` invalid input/base64, `403` non-localhost caller, `404` unknown route,
`405` method not allowed, `413` payload too large (50 MB max), `503` model not
available, `500` unexpected internal error.

## Key Rules
- **Only accept requests from localhost.** Validated in `before_request`
  (`127.0.0.1`, `::1`, `::ffff:127.0.0.1`).
- **Never install packages to the user's system Python.** Dependencies live in
  `flask/venv/` (tracked in git for this branch).
- **Return clear HTTP error codes.** Never return 200 with an error inside.

## Building and Testing
```bash
# Install optional OCR/inpainting dependencies inside the embedded Python
venv\Scripts\python.exe -m pip install -r requirements-ocr.txt

# Run in development (port configurable with MANGATL_FLASK_PORT)
venv\Scripts\python.exe app.py

# Run the unittest suite
venv\Scripts\python.exe -m unittest discover -s tests -v

# Verify the server is responding
curl http://127.0.0.1:5000/health
```

Heavy optional dependencies (`manga-ocr`, `paddleocr`, `opencv-python-headless`,
`pillow`, `numpy`) are listed but commented out in `requirements.txt`; install them
with `requirements-ocr.txt` (one command). The base server only needs Flask.

## Troubleshooting Common Errors
- **manga-ocr / PaddleOCR not installed:** `/health` reports `false` for that
  engine and the OCR endpoint returns `503`. Install the optional dependency in
  `flask/venv` (models download on first use).
- **Port already in use:** `FlaskServerManager` checks `/health` first and reuses
  an already-running server; otherwise it starts one on `flask.port`.
- **403 from non-localhost:** the server only accepts loopback callers by design.

## Review Checklist
- Every request validates that it comes from localhost.
- Error responses use appropriate HTTP status codes and JSON bodies.
- No imports from the user's system Python.
- `/health` endpoint returns 200 when the server is ready.
- Docstrings present on every function.
- No model downloaded to the user's system Python environment.
