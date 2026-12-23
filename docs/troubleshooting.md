# Solución de problemas

## Flask no arranca o el editor avisa que no está disponible

Síntomas: el editor abre, pero **Translate Page** falla con un error de OCR o
el estado indica que Flask no responde.

Comprobaciones:

1. Verificar que existe `flask\app.py` junto al proyecto/JAR o configurar
   `flask.script` en `%USERPROFILE%\.mangatl\config.properties`.
2. Comprobar el intérprete configurado con `flask.python` (o
   `MANGATL_FLASK_PYTHON`). Debe ser un Python con Flask instalado:
   `python -c "import flask; print(flask.__version__)"`.
3. Comprobar si el puerto está ocupado o ya hay un servidor sano:
   `curl http://127.0.0.1:5000/health`. La aplicación reutiliza un servidor sano;
   si hay otro proceso en el puerto, cambiar `flask.port` o cerrar el proceso.
4. Revisar los logs de la consola: `FlaskServerManager` vuelca la salida del
   subproceso con el prefijo `[flask]`.
5. Si el servidor tarda más en arrancar en un equipo lento, aumentar
   `flask.startup.timeout.seconds` (por defecto 15).
6. No exponer Flask a la red: solo acepta peticiones desde loopback; una
   petición no local recibe `403` por diseño.

## `503` al ejecutar OCR

`POST /ocr/japanese` o `/ocr/korean` devuelve `503` cuando el motor no está
instalado o no pudo cargarse. Comprobar `GET /health`:

```json
{"status":"ok","engines":{"japanese":false,"korean":true,"inpainting":true}}
```

Solución:

```powershell
cd flask
venv\Scripts\python.exe -m pip install -r requirements-ocr.txt
```

- Japonés usa `manga-ocr` (y PyTorch); el modelo se descarga la primera vez
  que se usa. PaddleOCR japonés no está incluido.
- Coreano usa `paddleocr`/`paddlepaddle` (PP-OCRv5).
- Si la instalación falla por espacio o por falta de compilador, usar
  selección manual (**Region** / **Select Missed Text**) mientras tanto; esa
  vía es el último recurso previsto y no depende de OCR automático.

## Error de traducción

- **Ollama:** comprobar que Ollama está en ejecución (`ollama serve`) y que la
  URL configurada coincide (por defecto `http://127.0.0.1:11434`). Verificar el
  modelo activo con `ollama list`; si falta, `ollama pull qwen2.5:7b` o elegir
  un modelo más pequeño como `qwen2.5:3b`.
- **Proveedores en la nube:** comprobar la API key en **Settings → API Keys** o
  las variables `MANGATL_*_API_KEY`; revisar cuota, saldo y conectividad.
- **Página fallida en lote:** el lote continúa y marca la página con `ERROR`;
  se puede reintentar solo esa página o usar **Retranslate** en un bloque.
- **Proveedor ausente:** no se sobrescribe la página; aparece un mensaje claro.

## Inpainting falla o deja texto

- Si Flask falla, el respaldo local Java2D rellena de blanco globos y máscaras
  (controlado por `inpainting.local.fallback`). Si se desactiva y Flask no está
  disponible, se lanza un error y se conserva la imagen limpia anterior.
- Máscaras o rectángulos que ocupan más del 60 % de la página se ignoran por
  seguridad; dibujar una máscara más ajustada o usar el borrador.
- JPEG suele requerir Pillow; sin OpenCV/Pillow el respaldo PNG puro solo
  procesa PNG. Instalar `opencv-python-headless numpy pillow`.
- El original nunca se modifica: si una limpieza queda mal, **Restore
  Original** vuelve al original conservando las máscaras y **Apply Cleaning**
  reconstruye.

## WebP en CBZ no se abre

TwelveMonkeys WebP está incluido en el JAR sombreado. Si aparece un error de
imagen, verificar que se está ejecutando el JAR sombreado recién generado
(`mvn clean package`) y no una copia antigua; comprobar que el CBZ/ZIP contiene
imágenes soportadas. Los formatos CBR/RAR no están soportados por el handler
actual de CBZ.

## PDF/CBZ exportado incorrecto

- La exportación se hace en el mismo formato que el archivo de salida elegido;
  usar la extensión correcta (`.png`, `.jpg`, `.pdf`, `.cbz`).
- Si la vista previa cambia al ocultar una capa, la exportación cambia igual
  (es el comportamiento esperado).
- Verificar que la carpeta destino sea escribible y que no esté bloqueada por
  otro programa.
- La exportación usa coordenadas de la imagen original y no capturas de
  pantalla; no debe depender del tamaño de la ventana.

## Proyecto no abre o falta una imagen

- `ProjectStore` lee proyectos v1 y los migra a v2 creando
  `project.json.v1.bak` antes de reescribir. Si la migración no puede
  completarse, no se modifica el archivo original.
- Si falta una imagen de página, se carga un marcador de posición y se añade
  una nota recuperable en los metadatos; el resto de páginas siguen
  disponibles.
- Un `project.json` corrupto se omite al listar proyectos recientes. Revisar
  manualmente la carpeta `%USERPROFILE%\.mangatl\projects\<id>\` y las copias
  `.bak`; no hay recuperación automática de JSON inválido.
- Cambiar `projects.dir` o `MANGATL_PROJECTS_DIR` para usar otra carpeta.

## No aparecen mis cambios de estilo o fuente

- Cambiar un estilo requiere un bloque seleccionado; el panel **Properties** se
  deshabilita si no hay selección.
- Si la fuente elegida no está instalada en el sistema, Java2D aplica un
  fallback (Dialog). El estilo guardado conserva el nombre solicitado.
- Un texto que no cabe ni con la fuente mínima se marca como **Overflow** en el
  filtro e incidencias; ampliar la caja o reducir el texto/interlineado.

## Undo/Redo no responde

- El historial es por página; cambiar de página y volver conserva el historial
  de esa página durante la sesión.
- Mientras hay una operación en curso (`busy`) o se escribe en un campo de
  texto, los atajos se ignoran intencionadamente.
- Un arrastre completo de movimiento/redimensionado cuenta como un único
  comando.

## La aplicación no abre en Windows

- Verificar Java 21 (`java -version`) si se ejecuta el JAR; el paquete
  `app-image` incluye su propio runtime.
- Revisar la consola para errores de JavaFX o falta del runtime de Visual C++
  en equipos muy limpios.
- Si se usa el paquete portable generado con `jpackage`, ejecutar
  `MangaTL.exe` dentro de la carpeta completa (no mover solo el `.exe`).
- En caso de duda, ejecutar `mvn -f app\pom.xml clean package` y usar
  `java -jar app\target\mangatl-1.0.0.jar`.

## Credenciales y privacidad

- Las API keys se guardan en `%USERPROFILE%\.mangatl\config.properties` con
  permisos de solo propietario y nunca en `project.json`, exportaciones ni logs.
  Limitación conocida del MVP: el archivo está en texto plano; no compartir ese
  archivo ni copiarlo a equipos no confiables.
- Las credenciales demo de login (`password123` / `123456`) son solo locales y
  configurables; no son autenticación de producción.
- `server/` y `web/` son scaffolds sin implementar; no hay backend real ni
  facturación en esta rama.

## Pruebas y diagnóstico rápido

```powershell
# Java
mvn -f app\pom.xml test

# Flask
cd flask
venv\Scripts\python.exe -m unittest discover -s tests -v
```

Si un fallo se reproduce, incluir en el reporte: versión de Java/Python, salida
de `/health`, sistema operativo, formato del archivo de entrada y pasos exactos.
No incluir API keys ni páginas con contenido sensible en el reporte.
