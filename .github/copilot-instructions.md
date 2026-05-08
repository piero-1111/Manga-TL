# MangaTL — Copilot Instructions

## Convenciones de comentarios — siempre obligatorias

Nombres en inglés. Comentarios en español.

Cada línea con comentario explicando qué hace y por qué:
```java
// Creamos un HttpClient nativo de Java 11+ para evitar dependencias externas
HttpClient client = HttpClient.newHttpClient();

// Concatenamos la base URL desde ServerConfig para poder cambiarla entre entornos
String url = ServerConfig.BASE_URL + "/auth/login";
```

Cada método con javadoc antes:
```java
/**
 * Envía la imagen al microservidor Flask y devuelve los globos detectados.
 * @param imagePath ruta absoluta a la imagen
 * @return lista de Bubble con texto y coordenadas
 * @throws OcrException si el microservidor no responde
 */
```

Cada clase con javadoc explicando su rol en la arquitectura:
```java
/**
 * MangaOcrProvider implementa OcrProvider usando el microservidor Flask local.
 * Es el provider por defecto para japonés. Se comunica via HTTP con localhost.
 */
```

## Patrones obligatorios

- MVC estricto: las clases en ui/ solo llaman a controllers/, nunca tienen lógica de negocio
- Strategy: todos los providers implementan su interfaz, nunca se instancian directamente
- Una responsabilidad por clase
- Sin excepciones ignoradas: todo error se loguea y se propaga o se muestra al usuario

## Interfaces clave

```java
public interface OcrProvider {
    List<Bubble> detectBubbles(String imagePath) throws OcrException;
    String getSupportedLanguage(); // "ja" o "ko"
}

public interface TranslationProvider {
    List<Bubble> translateBubbles(List<Bubble> bubbles, String targetLang) throws TranslationException;
    boolean requiresApiKey();
}

public interface FormatHandler {
    List<Path> extractPages(Path inputFile) throws FormatException;
    void repackage(List<Path> pages, Path outputFile) throws FormatException;
}
```

## Modelos de datos

```java
class Bubble {
    String id;
    double x, y, width, height; // coordenadas del globo en la imagen
    String originalText;        // texto detectado por OCR
    String translatedText;      // texto traducido
    boolean editedByUser;       // true si el usuario modificó la traducción manualmente
}

class ProcessingSession {
    List<Page> pages;
    PageState state;            // PENDING / PROCESSING / APPROVED / EDITED / SKIPPED
    OcrProvider ocrProvider;
    TranslationProvider translationProvider;
    String sourceLanguage;      // "ja" o "ko"
    String targetLanguage;      // "es" o "en"
}

class User {
    String id;
    String email;
    Plan plan;                  // FREE / PRO_MONTHLY / PRO_LIFETIME
    LocalDateTime planExpiresAt;
    List<String> deviceIds;     // máximo 2 dispositivos
    int pagesUsedToday;         // conteo siempre viene del servidor, nunca de la app
    LocalDateTime pagesResetAt;
}
```

## Paquetes Java

```
com.mangatl.ui.screens      → WelcomeScreen, MainScreen, EditorScreen, SettingsScreen
com.mangatl.ui.components   → BubbleOverlay, ThumbnailPanel, ProgressBar
com.mangatl.controllers     → AuthController, TranslationController, SettingsController
com.mangatl.services        → AuthService, LicenseService, TranslationService, InpaintingService, ExportService, UpdateService
com.mangatl.providers.ocr   → OcrProvider (interfaz), MangaOcrProvider, PaddleOcrProvider, GoogleVisionProvider, AzureVisionProvider
com.mangatl.providers.translation → TranslationProvider (interfaz), OllamaProvider, DeepLProvider, GoogleTranslateProvider
com.mangatl.installers      → PythonInstaller, MangaOcrInstaller, PaddleOcrInstaller, OllamaInstaller
com.mangatl.formats         → FormatHandler (interfaz), ImageHandler, PdfHandler, CbzHandler
com.mangatl.models          → User, Page, Bubble, ProcessingSession
com.mangatl.config          → AppConfig, ServerConfig
```