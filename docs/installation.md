# Instalación y prueba en Windows

Esta guía explica cómo compilar MangaTL, preparar un paquete de prueba para
Windows y verificar la instalación en un equipo limpio sin depender de las rutas
de desarrollo del autor.

## 1. Requisitos del equipo de compilación

- Windows 10/11 de 64 bits.
- JDK 21 con `java.exe` y `jpackage.exe` (por ejemplo Temurin 21).
- Maven 3.8+ (o el wrapper de Maven disponible en el equipo).
- Python 3.11 para ejecutar Flask y, si se desea, OCR/inpainting real.
- Opcional: Ollama para traducción local.
- Opcional para instaladores `.exe`/`.msi`: WiX Toolset 3.x en el `PATH`.
  El tipo `app-image` no necesita WiX.

El repositorio no debe distribuirse con `flask/venv/`, `app/target/` ni
`app/dist/`; son artefactos locales.

## 2. Entorno Python en el equipo de compilación

Desde la raíz del repositorio:

```powershell
cd flask
# Opción A: reutilizar el venv incluido en esta rama de desarrollo
venv\Scripts\python.exe -m pip install -r requirements.txt

# Opción B: crear un venv limpio (recomendado en otro equipo)
py -3.11 -m venv venv
venv\Scripts\python.exe -m pip install -r requirements.txt

# Motores opcionales de OCR e inpainting de calidad
venv\Scripts\python.exe -m pip install -r requirements-ocr.txt
```

Verificar el servidor y sus pruebas:

```powershell
venv\Scripts\python.exe -m unittest discover -s tests -v
venv\Scripts\python.exe app.py
# En otra terminal: curl http://127.0.0.1:5000/health
```

`requirements.txt` solo necesita Flask. `requirements-ocr.txt` incluye además
OpenCV, NumPy, Pillow, `manga-ocr`, `paddleocr` y `paddlepaddle`; la instalación
puede tardar y ocupar varios GB.

## 3. Compilar y ejecutar en desarrollo

```powershell
# Desde la raíz
$env:JAVA_HOME = 'C:\ruta\al\jdk-21'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn -f app\pom.xml clean package
mvn -f app\pom.xml test
```

Ejecutar el JAR sombreado o el plugin de JavaFX:

```powershell
java -jar app\target\mangatl-1.0.0.jar
# o
mvn -f app\pom.xml javafx:run
```

El JAR incluye JavaFX, PDFBox, Commons Compress, TwelveMonkeys WebP, Jackson,
Logback, etc. El empaquetado incremental `mvn -f app\pom.xml package` también
funciona: `pom.xml` excluye las firmas `META-INF/*.SF`, `*.DSA` y `*.RSA` que
rompían el shade.

## 4. Preparar el paquete de prueba

El script `scripts\build-windows-installer.ps1` compila, ejecuta las pruebas
(salvo `-SkipTests`), copia el JAR, los archivos Python de Flask sin `venv` ni
cachés y la documentación de usuario, y llama a `jpackage`:

```powershell
# Carpeta portable en app\dist\MangaTL (no requiere WiX)
powershell -ExecutionPolicy Bypass -File scripts\build-windows-installer.ps1

# Instalador nativo .exe (requiere WiX Toolset 3.x en el PATH)
powershell -ExecutionPolicy Bypass -File scripts\build-windows-installer.ps1 -Type exe

# Instalador .msi (requiere WiX Toolset 3.x en el PATH)
powershell -ExecutionPolicy Bypass -File scripts\build-windows-installer.ps1 -Type msi
```

Parámetros útiles:

| Parámetro | Descripción |
| --- | --- |
| `-Type app-image\|exe\|msi` | Tipo de artefacto; por defecto `app-image`. |
| `-Maven <ruta>` | Comando/ruta de Maven si no está en el `PATH`. |
| `-Jpackage <ruta>` | Ruta a `jpackage.exe` si no está en `JAVA_HOME` ni en el `PATH`. |
| `-SkipTests` | Omite los tests durante el empaquetado. |

Resultado del tipo `app-image` (verificado en el equipo de desarrollo):

```text
app\dist\MangaTL\
├── MangaTL.exe
├── runtime\            (JRE incluido por jpackage)
└── app\
    ├── mangatl-1.0.0.jar
    ├── MangaTL.cfg
    ├── flask\          (app.py, ocr_engine.py, inpainting.py, _png.py, ...)
    └── docs\
```

La aplicación busca `flask\app.py` junto al JAR, por lo que el paquete portable
encuentra el servidor local sin configurar rutas absolutas.

**Qué NO incluye el paquete:** Python, el `venv`, Flask, dependencias de OCR ni
modelos de IA. El equipo destino debe tener un Python 3.11 con Flask (o un
entorno configurado) y los modelos que se quieran usar.

## 5. Configurar el equipo destino

### Opción A: Python instalado en el equipo

Instalar Python 3.11 para Windows y Flask (mejor en un venv del usuario):

```powershell
py -3.11 -m venv "$env:USERPROFILE\.mangatl\venv"
& "$env:USERPROFILE\.mangatl\venv\Scripts\python.exe" -m pip install Flask
```

Crear `%USERPROFILE%\.mangatl\config.properties` (o usar **Settings**) con:

```properties
flask.python=C:\Users\TU_USUARIO\.mangatl\venv\Scripts\python.exe
```

`flask.script` se resuelve automáticamente a `flask\app.py` dentro del paquete.
Para OCR/inpainting real, instalar las dependencias opcionales en ese mismo
entorno (`pip install opencv-python-headless numpy pillow manga-ocr paddleocr
paddlepaddle`) o copiar/instalar los modelos necesarios.

### Opción B: Flask ya ejecutándose

Si el usuario inicia Flask manualmente en `127.0.0.1:5000`, la aplicación
reutiliza el servidor sano al arrancar (`GET /health`). Configurar
`flask.port` si se usa otro puerto.

### Opción C: Todo en el paquete portable

Para una prueba sin Python instalado, se puede copiar un Python embebido y las
dependencias dentro de `MangaTL\app\...` y apuntar `flask.python` a ese
ejecutable. Esto no está automatizado en el script y debe documentarse en la
prueba de release.

## 6. Prueba en Windows limpio (checklist)

No se ha ejecutado todavía una prueba completa en una máquina virtual Windows
limpia; usar esta lista como guía de aceptación:

1. Copiar `MangaTL` (o el instalador generado) a una VM Windows 10/11 sin JDK,
   Maven, Python ni el repositorio de desarrollo.
2. Arrancar `MangaTL.exe`. Debe abrir la pantalla de bienvenida; el editor debe
   abrir sin cuenta con **Open Editor**.
3. Comprobar que el editor muestra el aviso de Flask si Python no está
   configurado, pero sigue permitiendo abrir archivos, editar y exportar.
4. Configurar `flask.python` y reiniciar; verificar
   `http://127.0.0.1:5000/health` y que las funciones de OCR/inpainting locales
   responden.
5. Abrir una imagen PNG/JPG, un PDF y un CBZ (incluyendo una página WebP si es
   posible). Comprobar el orden de páginas y la exportación al mismo formato.
6. Con modelos instalados: procesar una página, editar texto/estilo, mover,
   redimensionar, undo/redo, guardar y reabrir el proyecto.
7. Con un proyecto v1 de prueba: abrir, verificar que se crea
   `project.json.v1.bak`, que textos/IDs se conservan y que el original no se
   modifica.
8. Probar glosario, contexto, reprocesamiento selectivo, protección de bloques
   editados, cancelación de lote y navegación de incidencias.
9. Ocultar capas y comprobar que preview y exportación coinciden.
10. Exportar imagen, PDF y CBZ y verificar resolución original, orden y ausencia
    de claves de API en `project.json`/exportaciones.

Registrar en la release cualquier diferencia entre el entorno de desarrollo y
la VM limpia (por ejemplo, falta de Python o de Visual C++ Redistributable).

## 7. Desinstalación y datos

- `app-image`: basta con borrar la carpeta `MangaTL`.
- `exe`/`msi`: usar **Agregar o quitar programas** de Windows.
- Los proyectos y la configuración del usuario viven en
  `%USERPROFILE%\.mangatl\` (`projects\`, `config.properties`) y no se borran
  automáticamente al desinstalar. Borrarlos manualmente si se desea una limpieza
  completa.
