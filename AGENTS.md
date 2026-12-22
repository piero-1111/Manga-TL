# MangaTL — Agent Guide

## Repo layout
- `app/` — JavaFX desktop app (Maven, Java 21). Main implemented component with JUnit 5 tests in `app/src/test/`.
- `flask/` — Local Flask OCR/inpainting microserver used by `app` (base64 JSON contract, localhost-only, unittest suite in `flask/tests/`); `flask/venv/` is tracked in git.
- `server/` — Intended FastAPI backend; scaffold-only in this branch (`server/AGENTS.md` only).
- `web/` — Intended Next.js site; scaffold-only in this branch (`web/AGENTS.md` only).

Component-specific guidance exists in `app/AGENTS.md` (deleted in working tree, present in git history/HEAD), `flask/AGENTS.md`, `server/AGENTS.md`, `web/AGENTS.md`. Prefer executable code/config when these docs disagree.

## Verified commands
Run from the component directory unless noted.

### `app/` (Java 21, JavaFX 21, Maven; `app/pom.xml`)
```bash
mvn clean package      # compile/package; shade plugin configured
mvn javafx:run         # run dev app; main class com.mangatl.Main
mvn test               # JUnit 5 + Mockito; tests under app/src/test/
mvn test -Dtest=ClassName
```

### `flask/` (Python/Flask)
```bash
venv\Scripts\python.exe app.py   # serves on 127.0.0.1:5000 (MANGATL_FLASK_PORT overrides)
curl http://127.0.0.1:5000/health
venv\Scripts\python.exe -m unittest discover -s tests -v
```
Optional OCR/inpainting deps are commented in `requirements.txt`; the base venv only has Flask.
`app` locates `flask/app.py` and `flask/venv` via `AppConfig` (config properties/env or project-root detection), not hardcoded paths.

## Architecture / gotchas
- **Java app wiring**: `Main` starts JavaFX, creates `FlaskServerManager`/`FlaskClient`, wires OCR/translation providers and controllers. UI should stay in `ui/`; business flow goes through controllers/services/providers (`.github/copilot-instructions.md`, package layout).
- **Flask contract**: implemented as `GET /health`, `POST /ocr/japanese`, `POST /ocr/korean`, `POST /inpaint` with base64 JSON (`{"image":"..."}`). `flask/AGENTS.md` and `FlaskClient.java` are aligned with this contract; `OcrResponseParser` maps `bubbles[].text` into `Bubble.originalText`.
- **Flask is local-only by design**. Keep binding/validation localhost-only; Java manages its lifecycle.
- **Repo hygiene**: `app/target/` and `flask/venv/` contain tracked/generated files; `.gitignore` is minimal. Avoid committing build/env artifacts unless intentionally vendoring.
- **Scaffolds are not implemented**: do not assume server/web build scripts, env files, or tests exist because component AGENTS mention them; confirm first.

## Conventions from existing instructions
- Names in English; comments/docs in Spanish; javadoc/docstring on classes/methods (`.github/copilot-instructions.md`).
- No silently ignored exceptions; one responsibility per class; no hardcoded URLs/ports/credentials outside config.
- Critical business rule from project docs: page counting belongs in `server/`, never `app/`. Translation pipeline order: `FormatHandler -> OcrProvider -> InpaintingService -> TranslationProvider -> BubbleOverlay`.
