# Requisitos de modelos y dependencias opcionales

MangaTL es usable sin ningún modelo de IA para abrir archivos, editar texto,
mover/redimensionar bloques, gestionar capas y máscaras, guardar y reabrir
proyectos. Los modelos solo son necesarios para OCR automático y traducción
automática.

Ningún modelo se descarga automáticamente al instalar la aplicación ni al abrir
un proyecto: toda descarga es una acción explícita del usuario.

## Resumen rápido

| Función | Componente | Descarga aproximada | Notas |
| --- | --- | --- | --- |
| Traducción local (por defecto) | Ollama + `qwen2.5:7b` | ~4,7 GB | Recomendado si hay GPU o 16 GB de RAM |
| Traducción local en portátiles | Ollama + `qwen2.5:3b` | ~1,9 GB | Buen equilibrio para 8 GB de RAM |
| Traducción local ligera | Ollama + `gemma2:2b` | ~1,6 GB | Rápido, menor precisión |
| OCR japonés | `manga-ocr` + PyTorch | Modelo descargado en el primer uso | Instalación pesada; CPU es suficiente, GPU acelera |
| OCR coreano | `paddleocr` + `paddlepaddle` | Modelo PP-OCRv5 descargado en el primer uso | PaddleOCR no incluye japonés en este proyecto |
| Inpainting de calidad | OpenCV (`opencv-python-headless`), NumPy | ~50–100 MB | Opcional; sin él se usa Pillow o PNG puro |
| Inpainting básico | Pillow o códec PNG incluido | 0–10 MB | Relleno blanco simple si no hay OpenCV |
| Servidor local | Flask | ~10 MB | Obligatorio para OCR/inpainting local |

Los tamaños son aproximados y dependen de la versión descargada.

## Traducción local con Ollama

1. Instalar [Ollama](https://ollama.com/) para Windows.
2. Descargar un modelo compatible (el catálogo de la pantalla de Ajustes usa
   los mismos identificadores):

   ```powershell
   ollama pull qwen2.5:7b
   ollama serve
   ```

3. En **Settings → Translation**, elegir `ollama`, la URL local
   (`http://127.0.0.1:11434` por defecto) y el modelo activo. El valor por
   defecto es `qwen2.5:7b`.

Modelos recomendados en el catálogo de la aplicación:

| Modelo | Tamaño | Perfil |
| --- | --- | --- |
| `qwen2.5:7b` | ~4,7 GB | Recomendado para manga/manhwa; mejor equilibrio |
| `qwen2.5:3b` | ~1,9 GB | Portátiles con 8 GB de RAM |
| `llama3.1:8b` | ~4,7 GB | Buen español/inglés general |
| `gemma2:9b` | ~5,5 GB | Traducción natural; GPU o 16 GB de RAM recomendados |
| `mistral:7b` | ~4,1 GB | Modelo abierto popular |
| `gemma2:2b` | ~1,6 GB | Muy ligero, menor precisión |

Requisitos orientativos de hardware:

- Edición manual, guardado, exportación e inpainting local: funcionan en
  equipos modestos sin GPU dedicada.
- `qwen2.5:3b` / `gemma2:2b` en CPU: aceptable para páginas de pocos globos.
- `qwen2.5:7b` o mayores: se recomienda GPU con al menos 8 GB de VRAM o un
  equipo con 16 GB de RAM; en CPU puede ser lento.

El contexto opcional y el glosario del proyecto se envían dentro del prompt
solo a proveedores que implementan traducción contextual (Ollama lo hace de
forma local; los proveedores en la nube reciben el texto y el contexto si el
usuario los elige).

## Traducción en la nube (alternativa opcional)

En **Settings → API Keys** se pueden configurar claves para:

- DeepL (`deepL.api.key` / `MANGATL_DEEPL_API_KEY`).
- Google Cloud Translation (`google.api.key` / `MANGATL_GOOGLE_API_KEY`).
- Anthropic Claude (`anthropic.api.key` / `MANGATL_ANTHROPIC_API_KEY`).
- Google Gemini (`gemini.api.key` / `MANGATL_GEMINI_API_KEY`).

Las claves se guardan en `~/.mangatl/config.properties` con permisos de solo
propietario y nunca se escriben en `project.json`, exportaciones ni logs de la
aplicación. Limitación conocida: el archivo se escribe en texto plano; antes de
una distribución comercial debe migrarse a un almacén de credenciales del sistema
operativo (Windows Credential Manager/DPAPI).

## OCR local con Flask

El microservidor local usa:

- **Japonés:** `manga-ocr` (modelo descargado la primera vez que se usa) y
  PyTorch. `PaddleOCR` japonés no está incluido en este proyecto.
- **Coreano:** `paddleocr` y `paddlepaddle` (PP-OCRv5).

Instalación con el entorno virtual del repositorio (o uno nuevo en el equipo
destino):

```powershell
cd flask
venv\Scripts\python.exe -m pip install -r requirements-ocr.txt
```

`requirements-ocr.txt` incluye Flask, OpenCV, NumPy, Pillow, `manga-ocr`,
`paddleocr` y `paddlepaddle`. La instalación es pesada y puede requerir varios
GB de disco. Si el equipo no tiene Python 3.11, crear un entorno nuevo:

```powershell
py -3.11 -m venv venv
venv\Scripts\python.exe -m pip install -r requirements-ocr.txt
```

Sin motores OCR instalados:

- `GET /health` responde `inpainting: true` y `japanese`/`korean: false`.
- `POST /ocr/japanese` o `/ocr/korean` responde `503` con un mensaje claro.
- El editor sigue funcionando con selección manual de regiones y edición
  manual; esa vía sigue siendo el último recurso cuando el OCR automático falla
  u omite texto.

## Inpainting

Orden de backend en Flask:

1. OpenCV TELEA (mayor calidad) si `opencv-python-headless` y NumPy están
   disponibles.
2. Pillow si está instalado (soporta JPEG, PNG y otros formatos comunes).
3. Códec PNG en Python puro incluido en `flask/_png.py`: solo PNG, relleno
   blanco.

Si Flask no está disponible o falla, Java puede aplicar el respaldo local
Java2D (relleno blanco de globos y máscaras) según
`inpainting.local.fallback`. El filtro de seguridad que ignora máscaras o
rectángulos que superan el 60 % del área de la página se aplica en Flask y en
Java.

Para respaldar o migrar un equipo sin instalar OpenCV/Pillow:

- Instalar solo Flask (`requirements.txt`) para OCR/inpainting vía servidor.
- El inpainting PNG puro funciona sin dependencias pesadas.
- Los CBZ con WebP se decodifican en Java gracias a TwelveMonkeys incluido en
  el JAR sombreado.

## Espacio en disco recomendado

- Aplicación Java y JAR sombreado: ~30 MB.
- Python 3.11 + Flask: ~50 MB.
- Dependencias de OCR (`manga-ocr`, `paddleocr`, PyTorch): varios GB.
- Modelos de OCR: ~0,5–1 GB adicionales en cachés del usuario.
- Ollama + `qwen2.5:7b`: ~5 GB o más según el modelo.
- Proyectos guardados: imágenes PNG por página; reservar varios GB para
  capítulos completos.

## Privacidad y red

- Flask escucha solo en `127.0.0.1` y rechaza peticiones no locales con `403`.
- Ollama y Flask se comunican por loopback.
- Solo se envía contenido a proveedores externos (DeepL, Google, Anthropic,
  Gemini) si el usuario los selecciona y configura su clave.
- Los proyectos guardados, JSON y exportaciones no contienen claves de API ni
  secretos de proveedores.
