# App Component — Java/JavaFX

Desktop app for Windows. Built with Java 11+, JavaFX, and Maven.
Packaged as a native .exe with jpackage.

## Architecture
Base package: `com.mangatl`. Structure:
- `ui/screens/` — JavaFX screens: WelcomeScreen, MainScreen, EditorScreen, SettingsScreen
- `ui/components/` — Reusable components: BubbleOverlay, ThumbnailPanel, ProgressBar
- `controllers/` — AuthController, TranslationController, SettingsController
- `services/` — AuthService, LicenseService, TranslationService, InpaintingService, ExportService, UpdateService
- `providers/ocr/` — OcrProvider (interface), MangaOcrProvider, PaddleOcrProvider, GoogleVisionProvider, AzureVisionProvider
- `providers/translation/` — TranslationProvider (interface), OllamaProvider, DeepLProvider, GoogleTranslateProvider
- `installers/` — PythonInstaller, MangaOcrInstaller, PaddleOcrInstaller, OllamaInstaller
- `formats/` — FormatHandler (interface), ImageHandler, PdfHandler, CbzHandler
- `models/` — User, Page, Bubble, ProcessingSession
- `config/` — AppConfig, ServerConfig

## Key Data Models

### Bubble
```
id              String    unique identifier
x, y            double    top-left coordinates of the bubble in the image
width, height   double    dimensions of the bubble
originalText    String    text detected by OCR (Japanese or Korean)
translatedText  String    text produced by the translation provider
editedByUser    boolean   true if the user manually modified the translation
```

### ProcessingSession
```
pages                List<Page>            all pages in the current session
state                PageState             PENDING / PROCESSING / APPROVED / EDITED / SKIPPED
ocrProvider          OcrProvider           active OCR provider
translationProvider  TranslationProvider   active translation provider
sourceLanguage       String                "ja" for Japanese, "ko" for Korean
targetLanguage       String                "es" for Spanish, "en" for English
```

### User
```
id              String          unique identifier
email           String          user email
plan            Plan            FREE / PRO_MONTHLY / PRO_LIFETIME
planExpiresAt   LocalDateTime   expiration date for PRO_MONTHLY
deviceIds       List<String>    registered device fingerprints (max 2)
pagesUsedToday  int             always fetched from server, never stored locally
pagesResetAt    LocalDateTime   when the daily page counter resets
```

## Key Rules
- **Strict MVC:** classes in `ui/` only call controllers. Never put business
  logic in a screen or component.
- **Strategy pattern:** all providers implement their interface. Never
  instantiate a concrete provider outside its controller.
- **One responsibility per class.** If a class does two things, split it.
- **Use `ServerConfig` for all URLs.** Never hardcode addresses or ports.
- **Never store the offline token in plaintext.** It must be encrypted.
  The token is valid for 7 days and stored locally after login.
- Python communication happens via HTTP to the Flask microserver on localhost.
  Always use `ServerConfig.FLASK_URL` as the base URL.
- Supported source languages: `"ja"` (Japanese), `"ko"` (Korean).
- Supported target languages: `"es"` (Spanish), `"en"` (English).

## Translation Pipeline
Steps must always be executed in this exact order:
1. `FormatHandler` extracts pages from the file.
2. `OcrProvider` detects bubbles and extracts original text.
3. `InpaintingService` erases the original text using OpenCV.
4. `TranslationProvider` translates each `Bubble`.
5. `BubbleOverlay` renders editable translated bubbles over the image.

Never skip or reorder these steps.

## Provider Interfaces

### OcrProvider
```java
List<Bubble> detectBubbles(String imagePath) throws OcrException;
String getSupportedLanguage(); // returns "ja" or "ko"
```

### TranslationProvider
```java
List<Bubble> translateBubbles(List<Bubble> bubbles, String targetLang) throws TranslationException;
boolean requiresApiKey();
```

### FormatHandler
```java
List<Path> extractPages(Path inputFile) throws FormatException;
void repackage(List<Path> pages, Path outputFile) throws FormatException;
```

## Building and Testing
```bash
# Compile the project
mvn clean package

# Run in development
mvn javafx:run

# Run all tests
mvn test

# Run a specific test class
mvn test -Dtest=ClassName

# Generate the Windows .exe
jpackage --input target/ --name MangaTL --main-jar mangatl.jar
```

## Troubleshooting Common Errors
- **JavaFX runtime components missing:** set `JAVA_HOME` to a JDK 11+
  with JavaFX included, or add the JavaFX SDK to the Maven configuration.
- **Flask connection refused:** the embedded Python microserver is not running.
  Verify that `PythonInstaller` completed successfully before launching Flask.
- **Token expired error on startup:** the offline token is older than 7 days.
  The user must log in again to refresh it.
- **jpackage not found:** jpackage requires JDK 14+. Upgrade the JDK.

## Review Checklist
- No business logic in `ui/` classes.
- No concrete provider instantiated outside its controller.
- `ServerConfig` used for all URLs — no hardcoded addresses or ports.
- Offline token stored encrypted, never in plaintext.
- Translation pipeline executes in the correct order.
- Javadoc present on every new class and method.
- No exception ignored silently.
