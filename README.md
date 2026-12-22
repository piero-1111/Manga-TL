# Manga-TL

Software de escritorio (JavaFX 21) para traducir manga japones y manhwa coreano
a español o inglés usando OCR, inpainting y proveedores de traducción (Ollama local,
DeepL o Google Cloud Translation).

## Arquitectura

- `app/` — Aplicación JavaFX + Maven (Java 21).
  - `config/` — `AppConfig` (properties del usuario + variables de entorno) y `ServerConfig`.
  - `models/` — `Bubble`, `Page`, `PageState`, `ProcessingSession`, `User`.
  - `formats/` — `FormatHandler` para imágenes, PDF (`PdfHandler`) y CBZ (`CbzHandler`).
  - `providers/ocr/` — OCR japonés (`MangaOcrProvider`) y coreano (`PaddleOcrProvider`)
    contra el microservidor Flask, más `GoogleVisionProvider` y `AzureVisionProvider`.
  - `providers/translation/` — `OllamaProvider`, `DeepLProvider`, `GoogleTranslateProvider`.
  - `services/` — `FlaskClient`, `FlaskServerManager`, `InpaintingService`,
    `ExportService`, `FormatHandlerFactory`, `OcrProviderFactory`, `AuthService`.
  - `controllers/` — `TranslationController` orquesta el pipeline
    `FormatHandler -> OcrProvider -> InpaintingService -> TranslationProvider -> BubbleOverlay`.
  - `ui/` — Pantallas y componentes (`EditorScreen`, `ImageEditorPane`, `BubbleOverlay`,
    `BubbleRenderer` para componer las traducciones al exportar).
- `flask/` — Microservidor local de OCR/inpainting. Solo acepta peticiones desde localhost.
- `server/` y `web/` — Scaffolds sin implementar en esta rama.

## Inicio rápido (MVP 1.0)

Requisitos: Java 21, Maven, Python 3.11 (el `flask/venv` incluido o uno propio) y,
para la traducción por defecto, [Ollama](https://ollama.com/) local.

```powershell
# 1. Dependencias de OCR/inpainting dentro del venv de Flask (descarga pesada, una sola vez)
cd flask
venv\Scripts\python.exe -m pip install -r requirements-ocr.txt

# 2. Modelo de traducción local de Ollama (en otra terminal dejar Ollama sirviendo)
ollama pull qwen2.5:7b
ollama serve

# 3. Compilar y ejecutar la aplicación
cd ..\app
mvn clean package
mvn javafx:run
```

Uso del editor:

1. Pulsar **Open Editor** en la pantalla de bienvenida (no requiere cuenta) o entrar con
   cualquier email y la contraseña demo `password123` (código de verificación `123456`).
2. **Open File** y elegir una imagen (PNG/JPG), un PDF o un CBZ.
3. Seleccionar idioma origen (**Japanese**/**Korean**) y destino (**Spanish**/**English**).
4. **Process Page** ejecuta OCR → inpainting → traducción sobre la página actual.
5. Doble clic sobre un globo permite editar la traducción manualmente.
6. **Export** guarda el documento en el mismo formato con las traducciones dibujadas.

Sin motores OCR instalados el editor abre y el inpainting local funciona, pero
`Process Page` mostrará un error indicando que el motor OCR no está disponible.
Sin Ollama (u otro proveedor configurado) el OCR y el inpainting funcionan, pero la
traducción fallará con un mensaje claro.

## Configuración

`AppConfig` lee `~/.mangatl/config.properties` (ruta sobreescribible con
`-Dmangatl.config=...`) y variables de entorno `MANGATL_<CLAVE>`. Claves principales:

| Clave | Variable de entorno | Valor por defecto |
| --- | --- | --- |
| `flask.host` | `MANGATL_FLASK_HOST` | `127.0.0.1` |
| `flask.port` | `MANGATL_FLASK_PORT` | `5000` |
| `flask.python` | `MANGATL_FLASK_PYTHON` | python del `flask/venv` o del PATH |
| `flask.script` | `MANGATL_FLASK_SCRIPT` | `flask/app.py` del proyecto |
| `ocr.provider` | `MANGATL_OCR_PROVIDER` | `flask` (`flask`, `google`, `azure`) |
| `translation.provider` | `MANGATL_TRANSLATION_PROVIDER` | `ollama` (`ollama`, `deepl`, `google`) |
| `ollama.url` | `MANGATL_OLLAMA_URL` | `http://127.0.0.1:11434` |
| `ollama.model` | `MANGATL_OLLAMA_MODEL` | `qwen2.5:7b` |
| `deepl.url` | `MANGATL_DEEPL_URL` | `https://api-free.deepl.com/v2/translate` |
| `deepl.api.key` | `MANGATL_DEEPL_API_KEY` | vacío |
| `google.translate.url` | `MANGATL_GOOGLE_TRANSLATE_URL` | endpoint de Google Cloud Translation v2 |
| `google.api.key` | `MANGATL_GOOGLE_API_KEY` | vacío |
| `google.vision.url` | `MANGATL_GOOGLE_VISION_URL` | endpoint de Google Cloud Vision |
| `azure.vision.endpoint` | `MANGATL_AZURE_VISION_ENDPOINT` | vacío |
| `azure.api.key` | `MANGATL_AZURE_API_KEY` | vacío |
| `language.source` | `MANGATL_LANGUAGE_SOURCE` | `ja` |
| `language.target` | `MANGATL_LANGUAGE_TARGET` | `es` |
| `auth.demo.password` | `MANGATL_AUTH_DEMO_PASSWORD` | `password123` |
| `auth.verification.code` | `MANGATL_AUTH_VERIFICATION_CODE` | `123456` |
| `inpainting.flask.enabled` | `MANGATL_INPAINTING_FLASK_ENABLED` | `true` |
| `inpainting.local.fallback` | `MANGATL_INPAINTING_LOCAL_FALLBACK` | `true` |
| `flask.startup.timeout.seconds` | `MANGATL_FLASK_STARTUP_TIMEOUT_SECONDS` | `15` |
| `http.timeout.seconds` | `MANGATL_HTTP_TIMEOUT_SECONDS` | `120` |

Ejemplo de `~/.mangatl/config.properties` para usar DeepL en lugar de Ollama:

```properties
translation.provider=deepl
deepl.api.key=TU_CLAVE_DEEPL
```

## Compilar y ejecutar

```bash
cd app
mvn clean package
mvn javafx:run
```

## Pruebas

```bash
# Java: JUnit 5 + Mockito (no requiere red ni modelos reales)
cd app
mvn test

# Flask: unittest del microservidor
cd flask
venv\Scripts\python.exe -m unittest discover -s tests -v
```

## Contrato del microservidor Flask

- `GET /health` → `{"status":"ok","engines":{"japanese":bool,"korean":bool,"inpainting":bool}}`
- `POST /ocr/japanese` y `POST /ocr/korean` → cuerpo `{"image":"<base64>"}`;
  respuesta `{"bubbles":[{"id","text","x","y","width","height"}]}`
- `POST /inpaint` → cuerpo `{"image":"<base64>","bubbles":[{x,y,width,height,id?}]}`;
  respuesta `{"image":"<base64 PNG>"}`

Los motores de OCR (`manga_ocr`, `paddleocr`) son opcionales: si no están instalados,
el endpoint responde `503` con JSON de error. El inpainting usa OpenCV o Pillow si
están disponibles y, si no, un codificador PNG puro incluido en `flask/_png.py`.

## Alcance de la versión 1.0 (MVP)

- Incluido: edición y procesamiento página a página de imágenes, PDF y CBZ; OCR
  japonés/coreano; inpainting; traducción con Ollama/DeepL/Google; edición manual de
  globos; exportación en el mismo formato con las traducciones compuestas; login local
  de demostración y pantalla de configuración/estado de Flask.
- Pendiente fuera de esta rama: backend `server/` (FastAPI) y sitio `web/` (Next.js),
  que siguen siendo scaffolds; autenticación real con servidor y facturación.
- Las credenciales demo y el código de verificación son locales y configurables;
  no deben usarse como autenticación de producción.
