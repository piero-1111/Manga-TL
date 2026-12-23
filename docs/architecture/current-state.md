# MangaTL — Estado actual (línea base Fase 0 y cierre Fases 1–8)

**Fecha:** 2026-12-22  
**Base analizada:** repositorio local `C:\Users\piero\Desktop\Manga-TL` (fuente de verdad)  
**Commit base:** `a4d7940 avance` + cambios no confirmados en el árbol de trabajo  
**Alcance:** las secciones 1–9 son la auditoría histórica de la Fase 0 (sin
refactorizar en ese momento). La sección 10 documenta el estado final tras
implementar las Fases 1–8.

> Nota: el árbol de trabajo ya contenía cambios previos sin confirmar respecto a `a4d7940`
> (proyectos guardables, editor con vista renderizada, selección manual, traducción por lotes,
> proveedores Claude/Gemini y pruebas Flask/Java). Esta auditoría describe el estado real de ese
> árbol, no solo el commit `HEAD`.

---

## 1. Árbol real del proyecto

```text
Manga-TL/
├── AGENTS.md
├── README.md
├── .gitignore
├── .github/
│   ├── copilot-instructions.md
│   ├── java-upgrade/
│   └── modernize/
├── app/
│   ├── pom.xml
│   ├── dependency-reduced-pom.xml   (generado por shade; ignorado en .gitignore)
│   ├── src/main/java/com/mangatl/
│   │   ├── Main.java
│   │   ├── config/
│   │   │   ├── AppConfig.java
│   │   │   └── ServerConfig.java
│   │   ├── controllers/
│   │   │   ├── AuthController.java
│   │   │   ├── ScreenController.java
│   │   │   └── TranslationController.java
│   │   ├── exceptions/
│   │   │   ├── FormatException.java
│   │   │   ├── InpaintingException.java
│   │   │   ├── OcrException.java
│   │   │   ├── ProjectException.java
│   │   │   └── TranslationException.java
│   │   ├── formats/
│   │   │   ├── CbzHandler.java
│   │   │   ├── FormatHandler.java
│   │   │   ├── ImageHandler.java
│   │   │   └── PdfHandler.java
│   │   ├── models/
│   │   │   ├── Bubble.java
│   │   │   ├── Page.java
│   │   │   ├── PageState.java
│   │   │   ├── ProcessingSession.java
│   │   │   ├── Project.java
│   │   │   ├── ProjectSummary.java
│   │   │   └── User.java
│   │   ├── providers/ocr/
│   │   │   ├── AzureVisionProvider.java
│   │   │   ├── GoogleVisionProvider.java
│   │   │   ├── MangaOcrProvider.java
│   │   │   ├── OcrProvider.java
│   │   │   ├── OcrResponseParser.java
│   │   │   └── PaddleOcrProvider.java
│   │   ├── providers/translation/
│   │   │   ├── AnthropicProvider.java
│   │   │   ├── DeepLProvider.java
│   │   │   ├── GeminiProvider.java
│   │   │   ├── GoogleTranslateProvider.java
│   │   │   ├── LanguageSupport.java
│   │   │   ├── LocalModelCatalog.java
│   │   │   ├── LocalModelInfo.java
│   │   │   ├── OllamaProvider.java
│   │   │   └── TranslationProvider.java
│   │   ├── security/PasswordHasher.java
│   │   ├── services/
│   │   │   ├── AuthService.java
│   │   │   ├── ExportService.java
│   │   │   ├── FlaskClient.java
│   │   │   ├── FlaskServerManager.java
│   │   │   ├── FormatHandlerFactory.java
│   │   │   ├── InpaintingService.java
│   │   │   ├── OcrProviderFactory.java
│   │   │   ├── OllamaModelService.java
│   │   │   ├── ProjectStore.java
│   │   │   └── TranslationProviderFactory.java
│   │   └── ui/
│   │       ├── Theme.java
│   │       ├── components/
│   │       │   ├── BubbleOverlay.java
│   │       │   ├── BubbleRenderer.java
│   │       │   ├── ImageEditorPane.java
│   │       │   └── ImageUtils.java
│   │       └── screens/
│   │           ├── EditorScreen.java
│   │           ├── LoginScreen.java
│   │           ├── MainScreen.java
│   │           ├── RegisterScreen.java
│   │           ├── SettingsScreen.java
│   │           ├── VerificationScreen.java
│   │           └── WelcomeScreen.java
│   ├── src/main/resources/com/mangatl/ui/theme.css
│   ├── src/test/java/com/mangatl/   (18 archivos de prueba + StubHttpServer)
│   └── target/                      (ignorado por .gitignore)
├── flask/
│   ├── app.py
│   ├── ocr_engine.py
│   ├── inpainting.py
│   ├── _png.py
│   ├── AGENTS.md
│   ├── requirements.txt
│   ├── requirements-ocr.txt
│   ├── tests/test_app.py
│   └── venv/                        (versionado en git; con cambios previos ajenos a esta auditoría)
├── server/
│   └── AGENTS.md                    (scaffold, sin implementación)
├── web/
│   └── AGENTS.md                    (scaffold, sin implementación)
├── docs/architecture/current-state.md  (este documento)
└── MangaTL_Documento_Implementacion_OpenCode (2).md
```

**Observaciones del árbol**

- `server/` y `web/` solo contienen `AGENTS.md`; no existe backend FastAPI ni sitio Next.js implementados.
- `flask/venv/` está versionado y presenta modificaciones/archivos no rastreados previos; no se tocó.
- No existe `app/AGENTS.md` en el árbol de trabajo ni en `HEAD` (`git show HEAD:app/AGENTS.md` falla),
  aunque `AGENTS.md` raíz lo menciona. Las instrucciones aplicables reales son `AGENTS.md`,
  `.github/copilot-instructions.md` y `flask/AGENTS.md`.
- El `README.md` está desactualizado respecto al código (no menciona Claude/Gemini, proyectos
  guardables, selección manual ni el renderizado unificado).

---

## 2. Clases y servicios del flujo actual

### Arranque y navegación

| Clase | Rol |
|---|---|
| `Main` | Inicia JavaFX, arranca `FlaskServerManager`, crea `FlaskClient`, proveedores OCR/traducción, `InpaintingService`, `TranslationController`, `ScreenController`, `AuthController`; recarga proveedores al guardar Ajustes. |
| `ScreenController` | Navegación entre bienvenida, login/registro/verificación, workspace, editor, ajustes; expone `showEditorScreen(String projectId)` para reanudar proyectos. |
| `WelcomeScreen` / `LoginScreen` / `RegisterScreen` / `VerificationScreen` | Pantallas de entrada y autenticación. |
| `MainScreen` | Workspace: estado de Flask, accesos a Ajustes/Editor y lista de proyectos recientes con Resume/Delete. |
| `SettingsScreen` | Configuración de proveedores, modelo local Ollama, API keys, OCR y seguridad; guarda en `AppConfig` y notifica recarga en vivo. |
| `Theme` | Aplica la hoja de estilos global `theme.css`. |
| `AuthController` / `AuthService` / `PasswordHasher` | Autenticación local, sesión y hash PBKDF2-SHA256 con sal. |

### Modelo de datos actual

| Clase | Rol |
|---|---|
| `Bubble` | Región rectangular (`id`, `x`, `y`, `width`, `height`), `originalText`, `translatedText`, `editedByUser`, `manual`, `copy()`. |
| `Page` | `index`, imagen original `BufferedImage` inmutable, imagen limpia opcional, lista mutable de `Bubble`, `PageState`, `getDisplayImage()` (limpia si existe). |
| `PageState` | `PENDING`, `PROCESSING`, `APPROVED`, `EDITED`, `SKIPPED`. |
| `Project` | Agrupa páginas, idiomas origen/destino, nombre, archivo fuente, timestamps e índice de página actual. |
| `ProjectSummary` | Resumen ligero para listar proyectos (páginas, traducidas, idiomas, fecha). |
| `ProcessingSession` | Sesión de procesamiento heredada (estado/proveedores/idiomas). |
| `User` | Datos de usuario/plan local. |

**No existen todavía** los modelos conceptuales de la Fase 1 del documento:
`PageDocument`, `TextBlock`, `TextStyle`, `Region`, `CleaningMask`, `Layer`, `ProcessingMetadata`,
adaptador `Bubble` ↔ `TextBlock`/`Region`, ni versionado/migración de esquema con respaldo.

### Formatos y carga

| Clase | Rol |
|---|---|
| `FormatHandler` | Interfaz `extractPages(File)` / `reconstruct(File, List<BufferedImage>, File)`. |
| `ImageHandler` | Lee/escribe imagen individual (PNG/JPG/JPEG/BMP/GIF). |
| `PdfHandler` | Extrae y reconstruye PDF con PDFBox. |
| `CbzHandler` | Extrae y reconstruye CBZ/ZIP con Commons Compress; soporta JPG/WebP/PNG gracias a TwelveMonkeys WebP. |
| `FormatHandlerFactory` | Selecciona handler por extensión. |
| `ExportService` | Carga páginas con el handler y exporta páginas renderizadas al formato de salida. |

### OCR, inpainting y traducción

| Clase | Rol |
|---|---|
| `OcrProvider` | Interfaz `detectBubbles(String imageBase64)` y `getSupportedLanguage()`. |
| `MangaOcrProvider` / `PaddleOcrProvider` | OCR local vía `FlaskClient` (`/ocr/japanese`, `/ocr/korean`). |
| `GoogleVisionProvider` / `AzureVisionProvider` | OCR en la nube configurables. |
| `OcrResponseParser` | Convierte JSON de burbujas a `List<Bubble>`. |
| `OcrProviderFactory` | Elige OCR según `AppConfig` y idioma (`flask`/`google`/`azure`). |
| `TranslationProvider` | Interfaz `translate(text, source, target)`, `requiresApiKey()`. |
| `OllamaProvider` | Traducción local vía Ollama `/api/chat`; prompt de sistema, temperatura baja y reintento heurístico si el destino `es` parece inglés. |
| `DeepLProvider` / `GoogleTranslateProvider` | APIs en la nube. |
| `AnthropicProvider` / `GeminiProvider` | APIs Claude y Gemini con prompts de sistema endurecidos. |
| `TranslationProviderFactory` | Elige proveedor (`ollama` por defecto, `deepl`, `google`, `claude`, `gemini`). |
| `LanguageSupport` / `LocalModelCatalog` / `LocalModelInfo` | Idiomas soportados y catálogo curado de modelos locales. |
| `OllamaModelService` | Lista modelos instalados (`/api/tags`) y descarga con progreso (`/api/pull`). |
| `InpaintingService` | Intenta Flask `/inpaint` y, si falla/está deshabilitado, respaldo local Java2D pintando los globos de blanco. |
| `TranslationController` | Orquesta OCR → inpainting → traducción; expone `processPage`, `translateBubbles`, `processImage`, `processManualRegion`, `updateProviders`. |

### Flask local

| Archivo | Rol |
|---|---|
| `flask/app.py` | Endpoints `GET /health`, `POST /ocr/japanese`, `POST /ocr/korean`, `POST /inpaint`; validación JSON/base64/coordenadas; límite 50 MB; rechazo 403 de peticiones no loopback; errores JSON con códigos HTTP. |
| `flask/ocr_engine.py` | Motores perezosos manga-ocr (japonés) y PaddleOCR (coreano); detección de regiones de globos/texto con OpenCV y filtros anti-ruido; devuelve cajas `(x,y,w,h)` y texto OCR. |
| `flask/inpainting.py` | `_normalize_rects`, filtro de rectángulos >60% del área, OpenCV TELEA → Pillow → PNG puro con relleno blanco; `is_available()` siempre true por el respaldo `_png`. |
| `flask/_png.py` | Códec PNG en Python puro y relleno blanco de respaldo. |
| `FlaskClient` | Cliente HTTP local con timeouts, health check y parseo de respuestas/errores. |
| `FlaskServerManager` | Resuelve script Python/venv, reutiliza servidor sano si existe, inicia subproceso local y lo detiene al cerrar. |

### Persistencia, renderizado y edición

| Clase | Rol |
|---|---|
| `ProjectStore` | Guarda/carga proyectos en `~/.mangatl/projects/<id>/` (configurable con `projects.dir` o `MANGATL_PROJECTS_DIR`): `project.json` + `pages/page_NNNN_original.png` / `page_NNNN_cleaned.png`; escritura atómica de JSON/PNG; `listSummaries`, `delete`, `snapshot`; ignora proyectos corruptos al listar. |
| `BubbleRenderer` | Renderizado AWT independiente de JavaFX: copia la imagen base, pinta fondo blanco redondeado y texto negro centrado con ajuste de fuente/líneas; mismo renderer para vista previa y exportación. |
| `ImageEditorPane` | `ImageView` + `Pane` de overlays; selección manual rectangular por arrastre con mapeo a píxeles de imagen; overlays transparentes clicables en la vista renderizada. |
| `BubbleOverlay` | Overlay de burbuja; doble clic abre `TextField` para edición inline; notifica con callback. |
| `ImageUtils` | Conversión `BufferedImage` ↔ `javafx.scene.image.Image`. |
| `EditorScreen` | Pantalla editor (≈1330 líneas): composición UI, carga de archivo/proyecto, pipeline por página y por lotes, selección manual, edición lateral/inline, refresco de preview con debounce, autoguardado, exportación y navegación. |

### Configuración y seguridad

| Clase | Rol |
|---|---|
| `AppConfig` | Configuración singleton en `~/.mangatl/config.properties` (o propiedad `mangatl.config`), sobrescribible por propiedades/entorno; escritura atómica con permisos solo propietario (POSIX/ACL Windows); URLs/puertos/rutas/proveedores; `getProjectsDir()`; detección de raíz de proyecto para `flask/app.py` y `venv`. |
| `ServerConfig` | URL base del backend (scaffold de autenticación/planes). |

---

## 3. Flujo actual de importación, procesamiento, renderizado, guardado y exportación

```text
INICIO (Main.init / Main.start)
  └─ AppConfig.get()
  └─ FlaskServerManager.start() -> python flask/app.py (127.0.0.1)
  └─ FlaskClient
  └─ OcrProviderFactory -> MangaOcrProvider / PaddleOcrProvider / GoogleVision / AzureVision
  └─ TranslationProviderFactory -> Ollama / DeepL / Google / Claude / Gemini
  └─ InpaintingService(flaskClient, config)
  └─ TranslationController(ocrJa, ocrKo, translation, flaskClient, inpainting)
  └─ ScreenController -> WelcomeScreen -> MainScreen / SettingsScreen / EditorScreen

IMPORTACIÓN (EditorScreen.handleOpenFile, en Task de fondo)
  └─ ExportService.loadPages(file)
       └─ FormatHandlerFactory.forFile
            ├─ ImageHandler.extractPages
            ├─ PdfHandler.extractPages
            └─ CbzHandler.extractPages
  └─ List<BufferedImage> -> List<Page> -> Project(fileName, ...)
  └─ ProjectStore.save(snapshot) en segundo plano (autoguardado)

PROCESAMIENTO POR PÁGINA (EditorScreen.handleProcessPage, en Task de fondo)
  └─ TranslationController.processImage(originalImage, source, target)
       ├─ 1. Serializar original a PNG base64
       ├─ 2. selectOcrProvider(source) -> detectBubbles(base64)
       │       └─ FlaskClient -> POST /ocr/japanese | /ocr/korean (Flask local)
       │          o proveedor cloud (Google/Azure)
       ├─ 3. InpaintingService.eraseText(original, bubbles)
       │       ├─ FlaskClient -> POST /inpaint (OpenCV/Pillow/PNG puro)
       │       └─ fallback local Java2D (blanco)
       └─ 4. translateBubbles(bubbles, source, target)
               └─ TranslationProvider.translate(texto, source, target) globo por globo
  └─ Page(cleanedImage, bubbles, state=APPROVED) -> actualiza Page actual

SELECCIÓN MANUAL (EditorScreen.handleManualRegion, último recurso, en Task de fondo)
  └─ Usuario arrastra rectángulo sobre página original (ImageEditorPane)
  └─ TranslationController.processManualRegion(page, x, y, w, h, source, target)
       ├─ Recorta región del original
       ├─ OCR solo del recorte
       ├─ Une textos detectados en un Bubble manual
       ├─ Inpainting incremental sobre cleanedImage existente o original
       ├─ Traduce solo el texto nuevo
       └─ Conserva intactos los globos previos (no retraduce) y añade el manual (EDITED)

TRADUCCIÓN POR LOTES (EditorScreen.handleTranslateAll)
  └─ Recorre páginas secuencialmente; omite APPROVED/EDITED
  └─ Ejecuta processImage página a página en Tasks encadenados
  └─ Se detiene ante primer fallo conservando las páginas ya traducidas

EDICIÓN Y VISTA PREVIA (hilo JavaFX + Task de render)
  └─ Panel lateral o doble clic en BubbleOverlay modifican Bubble.translatedText
       (marca EDITED, dirty, debounce de preview y autoguardado)
  └─ EditorScreen.refreshRenderedPreview -> BubbleRenderer.render(displayImage, bubbles)
       └─ mismo renderer usado al exportar -> ImageView en panel traducido
  └─ Panel lateral se reconstruye desde el mismo modelo Bubble

GUARDADO / REANUDACIÓN
  └─ EditorScreen.saveProjectAsync -> ProjectStore.snapshot(project)
       └─ ProjectStore.save en hilo daemon
            └─ pages/page_NNNN_original.png (solo si no existe)
            └─ pages/page_NNNN_cleaned.png (si existe cleanedImage)
            └─ project.json (version=1) escritura atómica
  └─ MainScreen lista ProjectStore.listSummaries -> Resume
       └─ ScreenController.showEditorScreen(id) -> EditorScreen.loadProjectAsync(id)
            └─ ProjectStore.load(id) -> Project/Page/Bubble -> restaura idiomas y página

EXPORTACIÓN (EditorScreen.handleExport, en Task de fondo)
  └─ Para cada Page: BubbleRenderer.render(page.getDisplayImage(), page.getBubbles())
  └─ ExportService.export(imageList, outputFile)
       └─ FormatHandlerFactory.forFile(outputFile)
            ├─ ImageHandler.reconstruct
            ├─ PdfHandler.reconstruct
            └─ CbzHandler.reconstruct
  └─ Avisa éxito/error en statusLabel
```

---

## 4. Dependencias entre JavaFX, Flask y proveedores

- **UI JavaFX (`ui/`)** depende de `controllers/` y `services/` (p. ej. `EditorScreen` instancia directamente `ExportService` y `ProjectStore`, y llama a `TranslationController`). La UI no contiene HTTP directo salvo `FlaskClient` inyectado para estado/health.
- **`controllers/` y `services/`** no dependen de JavaFX; usan AWT (`BufferedImage`, `Graphics2D`, `ImageIO`) para imagen y Java `HttpClient` para HTTP.
- **`models/`** son POJOs sin JavaFX (usan `java.awt.image.BufferedImage` en `Page`).
- **Proveedores OCR:** `MangaOcrProvider`/`PaddleOcrProvider` → `FlaskClient` → microservidor Flask local; `GoogleVisionProvider`/`AzureVisionProvider` → HTTP directo a APIs externas.
- **Proveedores de traducción:** `OllamaProvider` → HTTP local a Ollama; `DeepLProvider`/`GoogleTranslateProvider`/`AnthropicProvider`/`GeminiProvider` → HTTP a APIs externas; `OllamaModelService` → `/api/tags` y `/api/pull`.
- **Flask local:** solo se comunica con Java por HTTP loopback y JSON base64; motores OCR pesados (`manga-ocr`, PaddleOCR) y OpenCV/Pillow son dependencias opcionales cargadas de forma perezosa. En este entorno el venv base tiene Flask (y dependencias disponibles según lo instalado en `flask/venv`); manga-ocr/PaddleOCR pueden no estar disponibles y `/health` lo reporta.
- **Persistencia:** `ProjectStore` no depende de JavaFX ni de Flask; usa Jackson + `ImageIO`.
- **Configuración:** `AppConfig` es leído por `Main`, proveedores, `InpaintingService`, `FlaskClient/ServerManager`, `ProjectStore` y `EditorScreen`.

**Dependencias Maven declaradas (`app/pom.xml`)**

- Java 21, JavaFX 21.0.2 (`controls`, `fxml`, `graphics`, classifier `win`), Maven Shade Plugin 3.5.1, Surefire 3.2.5.
- Jackson `databind` + `jsr310` 2.16.1, PDFBox 3.0.1, Commons Compress 1.26.0, TwelveMonkeys `imageio-webp` 3.12.0.
- BouncyCastle `bcprov-jdk18on` 1.77 (firma de token offline), SLF4J 2.0.11 + Logback 1.4.14.
- Commons Configuration2 2.10.1, BeanUtils 1.9.4, Lang3 3.14.0, IO 2.15.1.
- JUnit Jupiter 5.10.1 y Mockito 5.8.0 (test).

---

## 5. Clases faltantes o referencias rotas

- **Referencias rotas:** ninguna. La compilación y las 117 pruebas Java pasan; no hay símbolos importados inexistentes en el repositorio local.
- **Clases del documento que sí existen en el repositorio local** (la instantánea del ZIP las omitía):
  `AppConfig`, `Page`, `PageState`, `Project`, `ProjectSummary`, `ExportService`, `ProjectStore`,
  `FormatHandlerFactory`, `BubbleRenderer`, `ImageUtils`, `InpaintingService`, todas las excepciones,
  `OcrProviderFactory`, `TranslationProviderFactory`, `OllamaModelService`, `LocalModelCatalog`,
  `LocalModelInfo`, `flask/ocr_engine.py`, `flask/inpainting.py`.
- **Clases/componentes del arquitectura objetivo aún no implementados:**
  - Modelo: `PageDocument`, `TextBlock`, `TextStyle`, `Region`, `CleaningMask`, `Layer`, `ProcessingMetadata`, adaptador explícito `Bubble` ↔ `TextBlock`/`Region`.
  - Editor: paquete `editor/` con comandos undo/redo, herramientas, selección y estado; `CoordinateMapper`.
  - Renderizado: separación formal `rendering/PageRenderer`, `TextRenderer`, `OverlayRenderer` (hoy `BubbleRenderer` está en `ui.components` y solo dibuja texto centrado con fuente fija).
  - Controladores/servicios: `EditorController` dedicado (hoy la lógica está concentrada en `EditorScreen`), traducción contextual/glosario, máscaras y capas.
- **Inconsistencias de documentación/estructura:** falta `app/AGENTS.md`; `README.md` desactualizado; `server/` y `web/` solo scaffolds; `flask/venv/` versionado.

---

## 6. Resultado de compilación y pruebas

### Java / Maven

Entorno: `JAVA_HOME=C:\Users\piero\.jdks\temurin-21.0.10`, Maven 3.8.5 offline.

| Comando | Resultado |
|---|---|
| `mvn -o -f app/pom.xml test` | **BUILD SUCCESS** — `Tests run: 117, Failures: 0, Errors: 0, Skipped: 0`. |
| `mvn -o -f app/pom.xml clean package -DskipTests` | **BUILD SUCCESS** — genera `app/target/mangatl-1.0.0.jar` (29,398,174 bytes) con dependencias WebP incluidas. |
| `mvn -o -f app/pom.xml package -DskipTests` (segunda ejecución sin `clean`) | **BUILD FAILURE** en `maven-shade-plugin:3.5.1:shade`: `Error creating shaded jar: Invalid signature file digest for Manifest main attributes`. Reproducible tras un empaquetado previo exitoso. |

**Explicación del fallo de empaquetado incremental:** el shade plugin reempaqueta un artefacto ya sombreado/firmado en ejecuciones sucesivas sin `clean`; los archivos de firma (`META-INF/*.SF`, `*.DSA`, `*.RSA`) de dependencias firmadas (p. ej. BouncyCastle) invalidan el manifiesto. `clean package` funciona. No se modificó `pom.xml` en Fase 0; corrección mínima propuesta para cuando se autorice: añadir `shade` filters para excluir `META-INF/*.SF`, `META-INF/*.DSA`, `META-INF/*.RSA` y/o `forceCreation`/recomendar `clean package`.

Distribución de pruebas Java (todas en verde): `AppConfigTest` (10), `TranslationControllerTest` (11), `FormatHandlersTest` (14), `ModelsTest` (5), `OcrProvidersTest` (8), `LocalModelCatalogTest` (3), `TranslationProvidersTest` (13), `PasswordHasherTest` (5), `AuthServiceTest` (5), `ExportServiceTest` (8), `FlaskClientTest` (11), `FlaskServerManagerTest` (3), `InpaintingServiceTest` (7), `OcrProviderFactoryTest` (3), `OllamaModelServiceTest` (5), `TranslationProviderFactoryTest` (1), `BubbleRendererTest` (5).

**Vacíos de prueba detectados:** no hay pruebas de `ProjectStore` (guardar/cargar/listar/snapshot/borrar/corrupción), migración, `EditorScreen`, `ImageEditorPane`, `ProjectSummary`, `processManualRegion`, reintento/idioma de `OllamaProvider` ni de la nueva UI de proyectos. Tampoco hay pruebas de integración de UI JavaFX.

### Python / Flask

Comando desde `flask/`: `venv\Scripts\python.exe -m unittest discover -s tests -v`.

- **22 pruebas ejecutadas, OK** (`Ran 22 tests in 0.300s`).
- Cubren `/health`, validación de payload/base64/coordenadas y rutas, inpainting PNG/oversized/unavailable, OCR 400/503, y detección de regiones de globos/texto (globo vs artefacto, columnas fusionadas, página en blanco, solo dibujo) y códec PNG puro.
- Dependencias pesadas de OCR/inpainting son opcionales; no se validó OCR japonés/coreano real ni inpainting OpenCV real en este entorno.

---

## 7. Riesgos y deuda técnica priorizados

### Crítico / P0

1. **Build incremental frágil:** `mvn package` sin `clean` falla por firmas en el shade; riesgo de entregar JAR obsoleto o roto. Mitigación: `clean package` documentado + filtros de firma en `pom.xml`.
2. **Modelo editable y migración inexistentes (MVP del documento):** no hay `PageDocument`/`TextBlock`/`TextStyle`/`Region`/`CleaningMask`/`Layer`, ni `schemaVersion` con migración determinista y respaldo; el `project.json` v1 actual no permite estilos, máscaras, capas ni futuras migraciones seguras.
3. **API keys en texto plano:** `AppConfig` guarda claves de proveedores en `~/.mangatl/config.properties` con permisos solo propietario, pero sin cifrado ni almacén seguro del SO. El documento exige no almacenar API keys en texto plano; hay que auditar/mitigar (keychain/DPAPI o cifrado) antes de distribución comercial.
4. **Sin `CoordinateMapper` ni edición de geometría:** fórmulas de escala/offset duplicadas entre `ImageEditorPane` y overlays; no se pueden mover/redimensionar bloques ni mantener consistencia formal en zoom/redimensionado.

### Alto / P1

5. **`EditorScreen` como clase Dios (~1330 líneas):** mezcla UI, carga, pipeline, guardado, exportación y refresco; difícil de probar y mantener. Extraer gradualmente a `EditorController`/servicios sin romper API.
6. **Pipeline rígido y traducción sin contexto:** `TranslationController` traduce globo por globo en secuencia, sin IDs/orden garantizado en respuesta contextual, glosario, cancelación ni reintentos configurables; protección de ediciones manuales solo cubre el flujo de selección manual (reprocesar página sobrescribe globos y `APPROVED`).
7. **Persistencia v1 con limitaciones:** `load` falla por completo si falta una imagen de una página; no hay validación de geometría/IDs duplicados ni recuperación parcial/advertencias; no guarda estilos/máscaras/capas/idioma-proveedor sin secretos/metadatos de procesamiento; el estado de página único (`APPROVED`) mezcla etapas.
8. **Cobertura de pruebas incompleta:** faltan pruebas de `ProjectStore`, migración, `processManualRegion`, heurística de idioma de Ollama, UI y coordenadas.
9. **Detección OCR/limpieza limitada:** heurísticas OpenCV pueden omitir texto suelto/rotado/fuera de globos; `/inpaint` solo acepta rectángulos; sin máscaras/polígonos ni pincel; PaddleOCR japonés no está disponible en este entorno (solo manga-ocr); OCR real no verificado end-to-end.
10. **Memoria con páginas grandes:** `Page` retiene original + limpia a resolución completa para todas las páginas del proyecto; sin miniaturas ni descarga de páginas no visibles.

### Medio / P2

11. **Estado y seguridad de configuración:** URLs con claves en query string en Google Vision/Translate y Gemini (`?key=`), aunque no se registren cuerpos; revisar exposición en logs/proxies. Permisos de `ProjectStore` no restringen ACL de proyectos (aunque no guardan API keys). `getDemoPassword()`/`getVerificationCode()` deben revisarse antes de distribución.
12. **Concurrencia:** tareas de fondo comparten referencias mutables `Page`/`Bubble`; hay snapshot para render/guardado y flag `busy`, pero conviene formalizar inmutabilidad/copias y cancelación segura. `translateAllRunning` se escribe pero no se lee.
13. **Higiene del repositorio:** `flask/venv/` versionado con cambios previos; `app/target` y `dependency-reduced-pom.xml` generados; `.opencode/` y documento de implementación sin confirmar; cambios funcionales previos sin commit; `README.md` desactualizado; `server/`/`web/` scaffolds.
14. **Flask/seguridad:** bind loopback y validación `remote_addr` correctos; mantener límites de tamaño, validación de coordenadas contra dimensiones reales de imagen (hoy valida números pero no rangos contra tamaño) y shutdown limpio. `engine_available` captura excepciones amplias para reportar `false` en `/health` (aceptable, pero loguear diagnóstico si se desea).

---

## 8. Plan de archivos propuesto para la Fase 1 (Modelo editable y compatibilidad)

> No se implementará hasta recibir confirmación explícita. Mantener `Bubble` y proyectos v1 abriendo sin pérdida.

### Nuevos (modelo sin JavaFX)

- `app/src/main/java/com/mangatl/models/Region.java` — rectángulo y polígono opcional; validación de dimensiones positivas y límites dentro de la imagen; mapeo a/desde `Bubble`.
- `app/src/main/java/com/mangatl/models/TextStyle.java` — familia, tamaño, color, negrita, cursiva, alineación H/V, interlineado, espaciado, márgenes y rotación con valores seguros.
- `app/src/main/java/com/mangatl/models/TextBlock.java` — ID estable, texto original/traducido, idiomas, geometría/región, tipo desconocido permitido, estado, edición manual, estilo, rotación, alineación, ajuste, visibilidad/bloqueo, metadatos de procedencia.
- `app/src/main/java/com/mangatl/models/CleaningMask.java` — ID, geometría/referencia de máscara, tipo, estado, origen automático/manual, parámetros y relación opcional con bloque/región. No se deriva implícitamente del rectángulo OCR como máscara definitiva.
- `app/src/main/java/com/mangatl/models/Layer.java` — capas mínimas: original bloqueada, limpieza/reconstrucción, texto traducido, manuales/efectos; visibilidad y bloqueo.
- `app/src/main/java/com/mangatl/models/ProcessingMetadata.java` — proveedor, fecha, estado/etapa y trazabilidad de OCR/traducción.
- `app/src/main/java/com/mangatl/models/PageDocument.java` — `id`, `schemaVersion`, `pageId`, referencia a imagen original, capas, `textBlocks`, `regions`, `cleaningMasks`, `processingMetadata`, timestamps; sin copias grandes de imagen en JSON.
- `app/src/main/java/com/mangatl/models/BubbleDocumentAdapter.java` (o `services/...` si se prefiere) — conversión explícita `Bubble` ↔ `TextBlock`/`Region` conservando ID (si existe), `manual` y `editedByUser`; sin fusionar máscara y texto.
- `app/src/main/java/com/mangatl/services/ProjectMigrationService.java` — migraciones deterministas v1 → v2, copia de seguridad previa (`project.json.v1.bak` o similar) antes de reescribir, validación de campos opcionales ausentes y referencias a recursos inexistentes con advertencias recuperables.

### Modificados

- `app/src/main/java/com/mangatl/models/Project.java` — añadir `schemaVersion` y relación compatible con `PageDocument`/`Page` sin romper getters/constructores existentes.
- `app/src/main/java/com/mangatl/models/Page.java` — enlace opcional al documento editable o adaptador de compatibilidad; conservar imágenes y API actual.
- `app/src/main/java/com/mangatl/services/ProjectStore.java` — serializar/deserializar `PageDocument` y campos nuevos con validación, backup y migración; mantener lectura de `project.json` v1; manejar recursos faltantes con advertencias en lugar de fallo total cuando sea recuperable.
- `app/src/main/java/com/mangatl/models/Bubble.java` — sin cambios de formato salvo lo mínimo necesario para el adaptador (preservar constructores y getters existentes).
- `docs/architecture/current-state.md` — actualizar al cerrar Fase 1 y documentar formato/migraciones.

### Pruebas nuevas/ampliadas

- `app/src/test/java/com/mangatl/models/PageDocumentTest.java` — creación, serialización/deserialización de todos los campos, campos opcionales ausentes.
- `app/src/test/java/com/mangatl/services/ProjectMigrationTest.java` — proyecto v1 antiguo abre sin pérdida de textos/IDs/flags; migración determinista; respaldo creado; recursos faltantes manejados.
- `app/src/test/java/com/mangatl/services/ProjectStoreTest.java` — ida y vuelta (guardar/cargar/comparar), atomicidad, archivo corrupto, listado, borrado, snapshot.
- `app/src/test/java/com/mangatl/models/BubbleDocumentAdapterTest.java` — mapeo `Bubble` ↔ `TextBlock`/`Region`, IDs estables, `manual`/`editedByUser`, región OCR no convertida implícitamente en máscara.

### Criterios de aceptación de Fase 1

- Proyecto v1 existente abre sin perder textos, traducciones, IDs ni flags.
- Proyecto nuevo guarda/carga todos los campos del modelo editable y documentos.
- El modelo no depende de JavaFX y la imagen original nunca se modifica.
- Una región OCR no se convierte implícitamente en máscara de limpieza.
- Migración con versión de esquema y respaldo; pruebas de serialización/migración en verde.
- `mvn -o -f app/pom.xml test` y `clean package` (con la corrección mínima de shade si se autoriza) en verde.

---

## 9. Limitaciones de esta auditoría

- No se ejecutó la interfaz JavaFX de forma interactiva ni se probó el flujo real con CBZ/PDF, Ollama en vivo, APIs cloud pagadas ni OCR pesado japonés/coreano (PaddleOCR no disponible aquí).
- El resultado de `mvn package` se verificó con `clean package` (éxito) y con `package` incremental (fallo de shade reproducible); no se modificó configuración Maven en Fase 0.
- No se auditaron secretos reales del usuario en `~/.mangatl/config.properties` (fuera del repositorio); solo el código y la configuración versionada.

**Estado histórico Fase 0:** completada. El usuario autorizó después ejecutar
todas las fases de forma automática; el resultado se documenta a continuación.

---

## 10. Cierre de Fases 1–8 (estado final)

### 10.1 Modelo editable y persistencia (Fases 1 y 6)

- Nuevo paquete `models/` sin JavaFX:
  - `PageDocument` (`SCHEMA_VERSION = 2`), `TextBlock`, `TextStyle`, `Region`
    (rectángulo + polígono opcional), `CleaningMask`, `Layer` (`ORIGINAL`
    bloqueada, `CLEANING`, `TEXT`, `MANUAL`), `ProcessingMetadata`.
  - `BlockState` (`DETECTED`, `OCR_COMPLETED`, `TRANSLATION_PENDING`,
    `TRANSLATED`, `CLEANING_PENDING`, `MANUAL_EDITED`, `ERROR`, `IGNORED`,
    `APPROVED`) y `WorkflowStage` (`UNPROCESSED`, `OCR_COMPLETED`,
    `TRANSLATION_PENDING`, `TRANSLATED`, `CLEANING_PENDING`, `ERROR`,
    `MANUAL_EDITED`, `REVIEW_PENDING`, `APPROVED`). `PageState` conserva sus
    5 valores históricos para compatibilidad.
  - `BubbleDocumentAdapter` convierte `Bubble` ↔ `TextBlock`/`Region`
    conservando ID, `manual` y `editedByUser`; una región OCR no se convierte
    implícitamente en máscara de limpieza.
- `Bubble` incorpora `style`, `visible` y `state` con copia profunda;
  `Page` enlaza un `PageDocument` y sincroniza documento ↔ globos.
- `Project` guarda `schemaVersion` y `glossary` (`getGlossary` devuelve copia
  inmutable; `setGlossary`/`putGlossaryEntry` mutan).
- `ProjectStore` v2 serializa capas, bloques, regiones, máscaras (`rect`,
  `polygon`, `brush` y parámetros), metadatos de procesamiento y glosario,
  sincroniza el documento antes de guardar, escribe JSON/PNG de forma atómica y
  valida entradas. Lee proyectos v1, crea `project.json.v1.bak` antes de
  reescribir, conserva textos/IDs/flags y tolera imágenes faltantes con
  marcador de posición y nota recuperable. Los proyectos corruptos se omiten
  al listar.
- Las imágenes originales se escriben una sola vez y nunca se sobrescriben.

### 10.2 Coordenadas, selección y edición (Fases 2–4)

- Paquete `editor/`:
  - `CoordinateMapper` con transformaciones imagen↔pantalla considerando zoom,
    pan y proporciones distintas; `clampImageRect` mantiene x/y y reduce
    ancho/alto dentro de límites respetando el mínimo; entradas no finitas se
    sanean.
  - `EditorTool` (`SELECT`, `TEXT`, `REGION`, `MASK_BRUSH`, `MASK_ERASER`, `PAN`).
  - `CommandHistory` por página con límite de memoria y comandos reversibles:
    `AddTextBlockCommand`, `DeleteTextBlockCommand`, `EditTextCommand`,
    `MoveElementCommand`, `ResizeElementCommand`, `ChangeTextStyleCommand`,
    `AddRegionCommand`, `DeleteRegionCommand`, `ModifyCleaningMaskCommand`,
    `ToggleLayerVisibilityCommand`.
- `ImageEditorPane` admite selección con tiradores, arrastre/redimensionado,
  zoom/pan sin alterar coordenadas del documento, creación de bloques/regiones y
  trazos de máscara; el modo de selección manual de OCR sigue disponible.
- `EditorScreen` integra barra de herramientas, panel tipográfico (familia,
  tamaño/fit automático, color #RRGGBB, negrita, cursiva, alineación,
  interlineado, rotación), duplicar/eliminar/retranslate, capas, filtros de
  bloques, atajos `Ctrl+Z`/`Ctrl+Y`/`Ctrl+Shift+Z`, glosario, contexto,
  incidencias, aprobación, before/after, restaurar original y exportación.
- `PageRenderer` (Java2D, sin JavaFX) es el renderer unificado: selecciona base
  original/limpia según capa `CLEANING`, omite texto si capa `TEXT` oculta y
  manuales si capa `MANUAL` oculta, aplica estilos/rotación/ajuste con fallback
  de fuente y renderiza a resolución original. `BubbleRenderer` delega en
  `PageRenderer.renderLegacy` conservando el contrato previo.

### 10.3 Limpieza no destructiva (Fase 5)

- Flask `/inpaint` acepta `masks` opcional (`rect`, `polygon`, `brush` con
  `radius`) manteniendo el contrato clásico de `bubbles`; valida estructura y
  números, recorta a la imagen y aplica el filtro >60 % del área en OpenCV,
  Pillow y PNG puro. Las pruebas Python cubren la API y el códec.
- `FlaskClient.performInpaintWithMasks` envía `bubbles` y máscaras opcionales;
  `InpaintingService.eraseWithMasks/eraseMasks/eraseMasksLocally` aplican el
  filtro >60 % (incluido el radio del pincel) y respaldo local/remoto.
- `TranslationController.applyManualCleaning` regenera la limpieza desde el
  original, globos y máscaras; las máscaras `erase`/`erase=true` restauran
  píxeles originales con soporte de elipse/polígono/trazo. Si falla, conserva
  la imagen limpia anterior. `restoreOriginal` oculta la limpieza sin borrar
  máscaras. Las máscaras se persisten y restauran con el proyecto.

### 10.4 Flujo de scanlation (Fase 7)

- `TranslationRequest`, `TranslationContext`, `ContextualTranslationProvider`,
  `ContextualTranslationService`: traducción atómica asociada a ID estable,
  coincidencias exactas de glosario sin llamar al proveedor, proveedor
  contextual y fallback; si falla no aplica cambios parciales. `OllamaProvider`
  implementa `translateWithContext` con contexto y glosario.
- `ReprocessResult`, `IssueDetector`, `PageIssue`, `CancellationToken`,
  `BulkProcessor` (tolerante a fallos por página, marca `ERROR` y continúa;
  cancelación segura entre páginas).
- `TranslationController`: `reprocessPageDetailed`/`reprocessPage` protegen
  bloques manuales/editados/traducidos, conservan ID/estilo/geometría y capas/
  máscaras/documento, registran conflictos si el OCR cambia el texto de un
  bloque protegido, no traducen páginas ya traducidas en lote y no dejan
  cambios parciales ante fallos. `translateBlock` retraduce solo un bloque de
  forma atómica. `processManualRegion` conserva la página, usa la imagen limpia
  como base y crea el bloque manual; `processImage` registra etapas y estados
  por bloque/página, incluido cero detecciones.
- `EditorScreen`: lote con cancelación, filtro/lista de incidencias con
  navegación, glosario, contexto, reprocesamiento selectivo y protección de
  trabajo manual.

### 10.5 Pruebas y build (verificado)

- Java/Maven (`mvn -o -f app/pom.xml test`): **185 pruebas, 0 fallos, 0
  errores, BUILD SUCCESS**. Incluye 25 clases de prueba: modelo/persistencia/
  migración, coordenadas, comandos, renderer, workflow, controlador (protección
  de reprocesamiento, fallos, glosario, limpieza manual/borrador, región
  manual), cliente Flask con máscaras, lote de 30 páginas con fallo/cancelación,
  formatos/exportación, proveedores, configuración y autenticación.
- Flask (`venv\Scripts\python.exe -m unittest discover -s tests -v`): **27
  pruebas, OK**.
- Empaquetado: `mvn clean package` y `mvn package` incremental (con filtros de
  firma en `pom.xml`) en verde; JAR sombreado con `Main-Class` y servicios WebP
  verificados; script `scripts/build-windows-installer.ps1` generó
  `app/dist/MangaTL` (`app-image`) con JAR, runtime, Flask y docs.

### 10.6 Riesgos de Fase 0 resueltos o mitigados

- Build incremental frágil: resuelto con filtros de firma en `pom.xml`.
- Modelo editable/migración inexistentes: implementados con esquema v2,
  respaldo `.bak` y pruebas.
- Sin `CoordinateMapper` ni geometría editable: implementados con pruebas.
- Pipeline sin contexto/glosario/protección: implementados con pruebas.
- `ProjectStore` sin pruebas ni campos nuevos: ampliado y cubierto.
- `/inpaint` solo rectángulos: añadidas máscaras y pruebas.
- Subtareas `translateAllRunning` no leída: corregido en el flujo de lote.

### 10.7 Limitaciones abiertas

- No se pudo probar de forma interactiva la GUI JavaFX, Ollama/APIs en vivo,
  OCR japonés/coreano real con modelos pesados ni inpainting OpenCV real en este
  entorno; PaddleOCR japonés sigue no disponible.
- La prueba en Windows limpio y los instaladores nativos `.exe`/`.msi` (WiX)
  no se ejecutaron; ver `docs/architecture/phase8-audit.md`.
- API keys en texto plano en `config.properties` y claves en query string en
  algunos endpoints cloud: documentado como riesgo para distribución comercial.
- Paquete de prueba sin Python/modelos embebidos: requiere configuración en el
  equipo destino.
- Páginas grandes se mantienen a resolución completa en memoria; no hay carga
  perezosa/miniaturas. El render fuera del hilo JavaFX y la cancelación por
  página están implementados.
- El backend `server/` y el sitio `web/` siguen siendo scaffolds; no hay
  autenticación real ni facturación.

**Estado final:** Fases 1–8 implementadas en el árbol de trabajo (cambios sin
commit); documentación de usuario, instalación, troubleshooting, modelos y
auditoría de distribución incluida en `docs/`.
