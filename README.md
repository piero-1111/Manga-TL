# Manga-TL

Software de escritorio (JavaFX 21) para traducir manga japonés y manhwa coreano
a español o inglés usando OCR, inpainting y proveedores de traducción (Ollama
local, DeepL, Google Cloud Translation, Anthropic Claude o Google Gemini).
Incluye un editor de scanlation con modelo editable, tipografía, undo/redo,
limpieza no destructiva por máscaras, capas, renderer unificado, glosario,
reprocesamiento protegido y exportación a imagen, PDF o CBZ.

## Arquitectura

- `app/` — Aplicación JavaFX + Maven (Java 21).
  - `config/` — `AppConfig` (properties del usuario + variables de entorno) y `ServerConfig`.
  - `models/` — modelo legado (`Bubble`, `Page`, `PageState`, `Project`, ...) y modelo editable v2
    (`PageDocument`, `TextBlock`, `TextStyle`, `Region`, `CleaningMask`, `Layer`,
    `ProcessingMetadata`, `BlockState`, `WorkflowStage`, `BubbleDocumentAdapter`).
  - `formats/` — `FormatHandler` para imágenes, PDF (`PdfHandler`) y CBZ (`CbzHandler`,
    con WebP vía TwelveMonkeys).
  - `editor/` — comandos reversibles (añadir/eliminar/editar/mover/redimensionar,
    estilos, regiones, máscaras, capas), `CommandHistory`, `EditorTool` y `CoordinateMapper`.
  - `render/` — `PageRenderer` Java2D independiente de JavaFX; preview y exportación
    comparten estilos, ajuste de fuente, rotación y visibilidad de capas.
  - `workflow/` — `BulkProcessor` con cancelación y aislamiento de fallos,
    `IssueDetector` (sin traducir/desbordamiento), traducción contextual y glosario.
  - `providers/ocr/` — OCR japonés (`MangaOcrProvider`) y coreano (`PaddleOcrProvider`)
    contra el microservidor Flask, más `GoogleVisionProvider` y `AzureVisionProvider`.
  - `providers/translation/` — `OllamaProvider` (con contexto/glosario), `DeepLProvider`,
    `GoogleTranslateProvider`, `AnthropicProvider`, `GeminiProvider`.
  - `services/` — `FlaskClient`, `FlaskServerManager`, `InpaintingService` (globos y
    máscaras `rect`/`polygon`/`brush` con filtro de seguridad >60 %), `ExportService`,
    `ProjectStore` (esquema v2, migración v1 con respaldo `.bak`, escritura atómica),
    `FormatHandlerFactory`, `OcrProviderFactory`, `TranslationProviderFactory`,
    `OllamaModelService`, `AuthService`.
  - `controllers/` — `TranslationController` orquesta el pipeline
    `FormatHandler -> OcrProvider -> InpaintingService -> TranslationProvider -> PageRenderer`
    e incluye reprocesamiento selectivo, limpieza manual, bloque individual y
    selección manual de regiones.
  - `ui/` — Pantallas y componentes (`EditorScreen`, `ImageEditorPane`, `BubbleOverlay`,
    `BubbleRenderer` delegado en `PageRenderer`).
- `flask/` — Microservidor local de OCR/inpainting. Solo acepta peticiones desde
  localhost; motores pesados opcionales.
- `server/` y `web/` — Scaffolds sin implementar en esta rama.
- `scripts/build-windows-installer.ps1` — Empaquetado de prueba con `jpackage`
  (`app-image`, `exe` o `msi`).
- `docs/` — Guía de usuario, instalación, solución de problemas, requisitos de
  modelos, auditoría de distribución y estado de arquitectura.

Documentación:

- [Guía de usuario](docs/user-guide.md)
- [Instalación y prueba en Windows](docs/installation.md)
- [Solución de problemas](docs/troubleshooting.md)
- [Requisitos de modelos y dependencias opcionales](docs/model-requirements.md)
- [Auditoría de distribución (Fase 8)](docs/architecture/phase8-audit.md)
- [Estado actual de la arquitectura](docs/architecture/current-state.md)

## Inicio rápido

Requisitos: JDK 21, Maven 3.8+, Python 3.11 (el `flask/venv` incluido en esta
rama o uno propio) y, para la traducción local por defecto,
[Ollama](https://ollama.com/).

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
# o ejecutar el JAR sombreado:
java -jar target\mangatl-1.0.0.jar
```

Uso básico del editor:

1. Pulsar **Open Editor** en la pantalla de bienvenida (no requiere cuenta) o entrar con
   cualquier email y la contraseña demo `password123` (código de verificación `123456`).
2. **Open** y elegir una imagen (PNG/JPG), un PDF o un CBZ (incluye WebP).
3. Seleccionar idioma origen (**Japanese**/**Korean**) y destino (**Spanish**/**English**).
4. **Translate Page** ejecuta OCR → inpainting → traducción sobre la página actual.
   **Translate All** procesa las páginas pendientes en orden con cancelación segura.
5. Seleccionar bloques para mover/redimensionar (tiradores) o editar tipografía en
   **Properties**; doble clic edita el texto inline. `Ctrl+Z`/`Ctrl+Y` deshacen y rehacen.
6. Herramientas **Add Text**, **Region** (OCR manual de último recurso), **Mask Brush**,
   **Mask Eraser** y **Pan**; `Ctrl` + rueda hace zoom.
7. **Apply Cleaning**, **Restore Original** y **Before / After** controlan la limpieza no
   destructiva; **Layers** oculta limpieza, texto o bloques manuales.
8. **Glossary**, campo de contexto, **Retranslate** y **Next Issue** apoyan el flujo de
   scanlation; **Approve Page** marca la página como aprobada.
9. **Save**/autoguardado conserva el proyecto; **Export** genera el archivo final con el
   mismo renderer y a resolución original.

Sin motores OCR instalados el editor abre y el inpainting local funciona, pero
`Process Page` mostrará un error indicando que el motor OCR no está disponible.
Sin Ollama (u otro proveedor configurado) el OCR y el inpainting funcionan, pero la
traducción fallará con un mensaje claro. La edición manual, importación, guardado y
exportación siguen disponibles sin modelos ni APIs.

## Configuración

`AppConfig` lee `~/.mangatl/config.properties` (ruta sobreescribible con
`-Dmangatl.config=...`) y variables de entorno `MANGATL_<CLAVE>`. Claves principales:

| Clave | Variable de entorno | Valor por defecto |
| --- | --- | --- |
| `flask.host` | `MANGATL_FLASK_HOST` | `127.0.0.1` |
| `flask.port` | `MANGATL_FLASK_PORT` | `5000` |
| `flask.python` | `MANGATL_FLASK_PYTHON` | python del `flask/venv` o del PATH |
| `flask.script` | `MANGATL_FLASK_SCRIPT` | `flask/app.py` del proyecto/paquete |
| `ocr.provider` | `MANGATL_OCR_PROVIDER` | `flask` (`flask`, `google`, `azure`) |
| `translation.provider` | `MANGATL_TRANSLATION_PROVIDER` | `ollama` (`ollama`, `deepl`, `google`, `claude`, `gemini`) |
| `ollama.url` | `MANGATL_OLLAMA_URL` | `http://127.0.0.1:11434` |
| `ollama.model` | `MANGATL_OLLAMA_MODEL` | `qwen2.5:7b` |
| `deepl.url` | `MANGATL_DEEPL_URL` | `https://api-free.deepl.com/v2/translate` |
| `deepl.api.key` | `MANGATL_DEEPL_API_KEY` | vacío |
| `google.translate.url` | `MANGATL_GOOGLE_TRANSLATE_URL` | endpoint de Google Cloud Translation v2 |
| `google.api.key` | `MANGATL_GOOGLE_API_KEY` | vacío |
| `google.vision.url` | `MANGATL_GOOGLE_VISION_URL` | endpoint de Google Cloud Vision |
| `anthropic.url` / `anthropic.api.key` | `MANGATL_ANTHROPIC_URL` / `MANGATL_ANTHROPIC_API_KEY` | endpoint Anthropic / vacío |
| `gemini.url` / `gemini.api.key` | `MANGATL_GEMINI_URL` / `MANGATL_GEMINI_API_KEY` | endpoint Gemini / vacío |
| `azure.vision.endpoint` | `MANGATL_AZURE_VISION_ENDPOINT` | vacío |
| `azure.api.key` | `MANGATL_AZURE_API_KEY` | vacío |
| `projects.dir` | `MANGATL_PROJECTS_DIR` | `~/.mangatl/projects` |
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

Las API keys se guardan solo en ese archivo de usuario (con permisos de
propietario) y no se escriben en `project.json`, exportaciones ni logs. Limitación
conocida del MVP: el archivo está en texto plano; ver
[auditoría de distribución](docs/architecture/phase8-audit.md).

## Compilar, probar y empaquetar

```bash
cd app
mvn clean package
mvn test
mvn javafx:run
```

Empaquetado de prueba para Windows (JAR + Flask + docs, runtime Java incluido):

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-windows-installer.ps1
# genera app\dist\MangaTL (app-image, no requiere WiX)
```

Ver [docs/installation.md](docs/installation.md) para `-Type exe`/`msi` (requiere
WiX), configuración de Python/Flask en el equipo destino y checklist de Windows
limpio.

## Pruebas

```bash
# Java: JUnit 5 + Mockito (no requiere red ni modelos reales)
cd app
mvn test

# Flask: unittest del microservidor
cd flask
venv\Scripts\python.exe -m unittest discover -s tests -v
```

Cobertura actual: 185 pruebas Java (modelo editable, persistencia/migración v1→v2,
coordenadas, comandos undo/redo, renderer unificado, workflow, controlador con
reprocesamiento protegido/limpieza manual/región manual, cliente Flask y máscaras,
lote de 30 páginas con fallo/cancelación, proveedores, formatos y exportación) y
27 pruebas Flask (contrato OCR/inpainting, máscaras rect/polygon/brush, validación,
seguridad localhost y motores opcionales).

## Contrato del microservidor Flask

- `GET /health` → `{"status":"ok","engines":{"japanese":bool,"korean":bool,"inpainting":bool}}`
- `POST /ocr/japanese` y `POST /ocr/korean` → cuerpo `{"image":"<base64>"}`;
  respuesta `{"bubbles":[{"id","text","x","y","width","height"}]}`
- `POST /inpaint` → cuerpo `{"image":"<base64>","bubbles":[{x,y,width,height,id?}],
  "masks":[opcional]}`; respuesta `{"image":"<base64 PNG>"}`. Las máscaras
  opcionales admiten `rect` (`x,y,width,height`), `polygon` (`points` de al menos
  3 puntos) y `brush` (`points` + `radius`). El contrato clásico con solo
  `bubbles` sigue funcionando igual.

Los motores de OCR (`manga-ocr`, `paddleocr`) son opcionales: si no están instalados,
el endpoint responde `503` con JSON de error. El inpainting usa OpenCV o Pillow si
están disponibles y, si no, un codificador PNG puro incluido en `flask/_png.py`.

## Alcance de la versión 1.0 (MVP)

- Incluido: edición y procesamiento página a página de imágenes, PDF y CBZ; OCR
  japonés/coreano; inpainting con máscaras; traducción con Ollama/DeepL/Google/
  Claude/Gemini; editor tipográfico con undo/redo; capas; glosario y contexto;
  reprocesamiento selectivo; proyectos v2 con migración v1; exportación coherente
  con la vista previa a resolución original; login local de demostración; pantalla
  de configuración/estado de Flask.
- Pendiente fuera de esta rama: backend `server/` (FastAPI) y sitio `web/` (Next.js),
  que siguen siendo scaffolds; autenticación real con servidor y facturación;
  almacén de credenciales del sistema operativo; prueba en VM Windows limpia e
  instaladores nativos `.exe`/`.msi` (requieren WiX); empaquetado todo-en-uno de
  Python/modelos.
- Las credenciales demo y el código de verificación son locales y configurables;
  no deben usarse como autenticación de producción.
