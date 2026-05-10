# Flask Component — OCR and Inpainting Microserver

Local Python Flask microserver. Runs inside embedded Python isolated
from the user's system Python. Only accepts requests from localhost.
Started and managed by the Java app — not a public server.

## Endpoints

### POST /ocr
Receives an image path and returns detected bubbles with text and coordinates.

Request:
```json
{ "image_path": "/absolute/path/to/image.jpg", "language": "ja" }
```

Response:
```json
{
  "bubbles": [
    { "id": "1", "x": 10.0, "y": 20.0, "width": 100.0, "height": 50.0, "original_text": "日本語" }
  ]
}
```

Supported languages: `"ja"` (manga-ocr), `"ko"` (PaddleOCR PP-OCRv5).

### POST /inpainting
Receives an image path and bubble coordinates, erases the original text
using OpenCV, and returns the path to the cleaned image.

Request:
```json
{
  "image_path": "/absolute/path/to/image.jpg",
  "bubbles": [
    { "id": "1", "x": 10.0, "y": 20.0, "width": 100.0, "height": 50.0 }
  ]
}
```

Response:
```json
{ "cleaned_image_path": "/absolute/path/to/image_cleaned.jpg" }
```

### GET /health
Returns 200 if the server is running. Used by the Java app to verify
the microserver is ready before sending OCR or inpainting requests.

## Key Rules
- **Only accept requests from localhost.** Validate the origin on every request.
- **Never install packages to the user's system Python.** All dependencies
  run inside embedded Python in the app folder.
- **Return clear HTTP error codes.** Never return 200 with an error inside.
  Use 400 for invalid input, 503 when a model is not loaded.
- OCR for Japanese: manga-ocr (~500MB, downloaded on demand).
- OCR for Korean: PaddleOCR PP-OCRv5 (~50MB, downloaded on demand).
- Inpainting: OpenCV (included with the embedded Python environment).

## Building and Testing
```bash
# Install dependencies inside embedded Python
pip install -r requirements.txt

# Run in development
python app.py

# Run tests
pytest tests/

# Verify the server is responding
curl http://localhost:5000/health
```

## Troubleshooting Common Errors
- **manga-ocr import error:** the model has not been downloaded yet.
  Run `MangaOcrInstaller` from the Java app to trigger the download.
- **PaddleOCR import error:** same as above — run `PaddleOcrInstaller`.
- **Port 5000 already in use:** another process is using the port.
  The Java app should check for this before starting Flask and show
  a clear error message to the user.
- **Permission denied on image path:** the path received from Java is
  not accessible. Verify the Java app sends absolute paths only.

## Review Checklist
- Every endpoint validates that the request comes from localhost.
- Error responses use appropriate HTTP status codes (never 200 with errors).
- No imports from the user's system Python.
- `/health` endpoint returns 200 when the server is ready.
- Docstrings present on every function.
- No model downloaded to the user's system Python environment.
