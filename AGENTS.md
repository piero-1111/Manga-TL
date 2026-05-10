# MangaTL — Contributor Guide

## Repository Layout
- `app/`: Java/JavaFX desktop app. Packaged as Windows .exe with jpackage.
  This is the only component with committed source code in this branch.
- `flask/`: Local Python Flask microserver. Handles OCR and inpainting.
  Currently scaffold-only in this branch (`flask/AGENTS.md`).
- `server/`: Python FastAPI backend. Handles accounts, limits, and licenses.
  Currently scaffold-only in this branch (`server/AGENTS.md`).
- `web/`: Next.js website. Landing, download, pricing, FAQ, and support.
  Currently scaffold-only in this branch (`web/AGENTS.md`).

## General Guidance
- **Never mix code between components.** Each has its own stack and dependencies.
- **Page counting always happens in `server/`, never in `app/`.** This is a
  critical business rule — never move this logic to the client side.
- **Never hardcode URLs, ports, or credentials.** Use `ServerConfig` in Java
  and environment variables in Python.
- All names (classes, methods, variables) in English.
- All comments in Spanish.
- Every line of code has a comment in Spanish explaining what it does and why.
- Every method has a javadoc or docstring before it.
- Every class has a javadoc or docstring explaining its role in the architecture.
- No silently ignored exceptions — every error is logged and propagated
  or shown to the user with a clear message.
- One responsibility per class. If a class does two things, split it.

## Translation Pipeline
The core translation flow must always follow this exact order:

```
FormatHandler → OcrProvider → InpaintingService → TranslationProvider → BubbleOverlay
```

1. `FormatHandler` detects the file type and extracts pages.
2. `OcrProvider` detects bubbles and extracts original text.
3. `InpaintingService` erases the original text from the image using OpenCV.
4. `TranslationProvider` translates each `Bubble`.
5. `BubbleOverlay` renders editable translated bubbles over the image.

Never skip or reorder these steps. Never call `TranslationProvider` before
`InpaintingService` has cleaned the image.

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
pagesUsedToday  int             always fetched from server, never from app
pagesResetAt    LocalDateTime   when the daily page counter resets
```

## Building

### App (Java)
```bash
# Compile the project
mvn clean package

# Run in development
mvn javafx:run

# Run tests
mvn test

# Generate the Windows .exe
jpackage --input target/ --name MangaTL --main-jar mangatl.jar
```

### Flask (Python)
```bash
# Install dependencies
pip install -r requirements.txt

# Run in development
python app.py

# Verify the server is responding
curl http://localhost:5000/health
```

### Server (FastAPI)
```bash
# Install dependencies
pip install -r requirements.txt

# Run in development
uvicorn main:app --reload

# Run with Docker
docker build -t mangatl-server .
docker run -p 8000:8000 --env-file .env mangatl-server
```

### Web (Next.js)
```bash
# Install dependencies
npm install

# Run in development
npm run dev

# Production build
npm run build
```

## Troubleshooting Common Errors

- **Flask server does not start:** embedded Python is not installed yet.
  Run `PythonInstaller` from the app before starting Flask.
- **manga-ocr model not found:** the model has not been downloaded yet.
  Run `MangaOcrInstaller` to download it on demand (~500MB).
- **FastAPI cannot connect to Supabase:** environment variables are missing.
  Check that `.env` contains `SUPABASE_URL` and `SUPABASE_KEY`.
- **Maven build fails with JavaFX errors:** JavaFX SDK path is not configured.
  Verify `JAVA_HOME` points to a JDK 21 installation (matches `app/pom.xml`).
- **jpackage not found:** jpackage is included in JDK 14+. Upgrade the JDK.

## Commit Messages
Every commit must answer:
- **What changed?**
- **Why?**
- **Breaking changes?**
- **Does this touch page counting logic?** If yes, verify it stays in `server/`.

## Review Checklist
- Build passes without errors for the affected component.
- No hardcoded URLs, ports, or credentials anywhere in the diff.
- Page counting logic exists only in `server/`, not in `app/`.
- Translation pipeline follows the correct order.
- Every new class has its javadoc or docstring.
- Every new method has its javadoc or docstring.
- No exceptions ignored silently.
- New features have corresponding tests.

## Boundaries
- **Ask first:**
  - Changes that affect more than one component simultaneously.
  - New external dependencies.
  - Changes to the authentication or license validation logic.
- **Never:**
  - Commit secrets, API keys, or credentials.
  - Move page counting logic to the client (`app/`).
  - Hardcode `localhost` or port numbers outside of config files.
  - Auto-install software on the user's system outside of the designated
    installers in `app/src/main/java/com/mangatl/installers/`.
  - Skip or reorder steps in the translation pipeline.
