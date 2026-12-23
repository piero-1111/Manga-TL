# Auditoría de distribución y preparación comercial (Fase 8)

**Fecha:** 2026-12-22  
**Alcance:** revisión de rutas, credenciales, empaquetado Java/Python,
dependencias opcionales, documentación de modelos y guías de usuario/solución de
problemas. No se añadió un sistema de licencias nuevo.

## 1. Rutas

### Hallazgos

- No se encontraron rutas absolutas del autor (`C:\Users\...`, `Desktop\Manga-TL`)
  ni rutas Unix personales en `app/src/main/java`, `flask/*.py` ni
  `flask/tests`. La única mención a la ruta local está en la auditoría histórica
  `docs/architecture/current-state.md` (Fase 0), que es documentación, no
  código.
- `AppConfig` centraliza la configuración:
  - Archivo del usuario: `~/.mangatl/config.properties`, sobrescribible con
    `-Dmangatl.config=...`.
  - Proyectos: `~/.mangatl/projects` por defecto, sobrescribible con
    `projects.dir` o `MANGATL_PROJECTS_DIR`.
  - Flask: resuelve `flask/app.py` y `flask/venv/Scripts/python.exe` a partir de
    la raíz del proyecto o de la ubicación del JAR; se puede sobrescribir con
    `flask.script` y `flask.python`; último recurso `python` del `PATH`.
- `FlaskServerManager` fija el directorio de trabajo en la carpeta de
  `flask/app.py`, pasa el puerto por `MANGATL_FLASK_PORT` y no usa rutas
  absolutas.
- Los proyectos guardan referencias relativas (`pages/page_NNNN_*.png`) y
  `sourcePath` del archivo importado (solo como metadato de origen).

### Resultado

Aprobado para desarrollo y paquete `app-image`: el paquete generado por
`scripts/build-windows-installer.ps1` coloca `flask/` junto al JAR y
`AppConfig.findProjectRoot()` lo localiza automáticamente en el equipo destino.

### Limitación / acción pendiente

- El paquete no incluye Python ni un `venv` portable. En un Windows limpio hay
  que instalar Python 3.11 + Flask o configurar `flask.python`; la guía
  `docs/installation.md` describe las opciones. Para distribución comercial
  futura conviene empaquetar un Python embebido con las dependencias elegidas.

## 2. Credenciales y secretos

### Hallazgos

- Las API keys de DeepL, Google, Anthropic y Gemini se leen de
  `config.properties` o variables de entorno `MANGATL_<CLAVE>`; no hay claves
  hardcodeadas en el código.
- `AppConfig` guarda el archivo con escritura atómica y restringe permisos al
  propietario (ACL/POSIX según plataforma). En Windows el archivo sigue siendo
  texto plano legible por el usuario propietario; no hay cifrado DPAPI ni
  Windows Credential Manager.
- `project.json` (v1 y v2), snapshots y exportaciones no serializan API keys ni
  configuración de proveedores. El glosario y los textos sí se guardan, como es
  esperado.
- Los logs registran nombres de proveedores/estado, no claves. Las pruebas de
  proveedores usan claves ficticias.
- El login local de demostración usa una contraseña/código por defecto
  configurables (`auth.demo.password`, `auth.verification.code`) y
  `PasswordHasher` PBKDF2-SHA256 con sal para la contraseña local
  personalizada. Son credenciales de MVP local, no de producción.
- Algunos proveedores en la nube construyen URLs con `?key=...` (Google
  Vision/Translate y Gemini). Aunque no se registran en logs de la aplicación,
  pueden aparecer en proxies o historiales de red.

### Resultado

Cumple el requisito de no incluir API keys en proyectos, JSON, logs ni
exportaciones. **Riesgo abierto documentado:** almacenamiento en texto plano de
API keys en `config.properties` y claves en query string en algunos endpoints
cloud. Antes de distribución comercial se recomienda integrar Windows
Credential Manager/DPAPI (o almacén del SO) y mover claves a cabeceras cuando la
API lo permita.

## 3. Empaquetado Java / Python

### Hallazgos

- `mvn clean package` genera `app/target/mangatl-1.0.0.jar` (sombreado,
  ~29 MB) con `Main-Class: com.mangatl.Main` y los recursos de servicio de
  TwelveMonkeys WebP (`META-INF/services/javax.imageio.spi.ImageReaderSpi`).
- El fallo de `mvn package` incremental detectado en Fase 0 se corrigió en
  `pom.xml` excluyendo `META-INF/*.SF`, `*.DSA` y `*.RSA`; verificado con
  ejecuciones consecutivas con y sin `clean` y con el script de empaquetado.
- `scripts/build-windows-installer.ps1` usa `jpackage` del JDK 21:
  - `-Type app-image`: genera `app/dist/MangaTL` (probado en este entorno;
    incluye runtime, JAR, Flask y docs).
  - `-Type exe|msi`: preparado con opciones de menú/accesos directos, pero
    **no probado** en este entorno porque WiX Toolset 3.x no está instalado
    (`candle.exe`/`light.exe` ausentes). Si WiX no está instalado, el script
    falla con un mensaje claro y sugiere `app-image`.
- Python/Flask es un subproceso local; no se intenta compilarlo dentro del JAR.
  El script copia solo los `.py`, requirements y `AGENTS.md` de Flask, sin
  `venv`, `tests` ni cachés.

### Resultado

Empaquetado Java reproducible y paquete portable de prueba operativo. Los
instaladores nativos `.exe`/`.msi` requieren WiX y deben validarse en una
máquina de release.

## 4. Dependencias opcionales

### Hallazgos

- Base Flask: solo `Flask>=3.0`. Los motores pesados están comentados en
  `requirements.txt` y agrupados en `requirements-ocr.txt`.
- OCR japonés (`manga-ocr` + PyTorch) y coreano (`paddleocr` + `paddlepaddle`)
  son opcionales; si faltan, `/health` informa `false` y `/ocr/*` responde
  `503` con JSON de error.
- Inpainting: OpenCV TELEA → Pillow → códec PNG puro incluido. El respaldo PNG
  funciona sin dependencias pesadas.
- Java: JavaFX, PDFBox, Commons Compress, TwelveMonkeys WebP, Jackson,
  BouncyCastle, SLF4J/Logback, Commons Configuration/BeanUtils/Lang/IO quedan
  dentro del JAR sombreado; JUnit y Mockito son solo de test.
- Modelos de IA no se descargan automáticamente; el catálogo de modelos de
  Ollama y la pantalla de Ajustes permiten descarga explícita.

### Resultado

La aplicación sigue siendo útil para abrir, editar, limpiar con respaldo local,
guardar y exportar aunque no haya modelos ni dependencias opcionales. La
documentación de requisitos está en `docs/model-requirements.md`.

## 5. Documentación creada/actualizada

- `docs/model-requirements.md`: modelos Ollama, tamaños, hardware, OCR,
  inpainting, disco, privacidad.
- `docs/installation.md`: compilación, entorno Python, script de empaquetado,
  configuración en equipo destino y checklist de Windows limpio.
- `docs/user-guide.md`: flujo completo del editor, herramientas, tipografía,
  undo/redo, máscaras, capas, glosario, incidencias, guardado y exportación.
- `docs/troubleshooting.md`: diagnóstico de Flask/OCR/traducción/inpainting,
  formatos, proyectos, estilos, empaquetado y credenciales.
- `docs/architecture/current-state.md`: actualización de cierre de Fases 1–8.
- `README.md`: arquitectura y comandos actualizados.
- `flask/AGENTS.md`: contrato `masks` opcional documentado.

## 6. Prueba en Windows limpio

**Estado:** pendiente de ejecución manual en una VM Windows limpia. El entorno
actual es el equipo de desarrollo con JDK, Maven, Python, Ollama y artefactos
previos, por lo que no sustituye una prueba limpia. La checklist detallada está
en `docs/installation.md` (sección 6). Se generó y verificó la estructura del
paquete `app-image`; no se abrió la GUI de forma interactiva desde el paquete.

## 7. Resumen de riesgos abiertos

| Riesgo | Severidad | Mitigación actual | Pendiente |
| --- | --- | --- | --- |
| API keys en texto plano en `config.properties` | Alto para distribución comercial | Permisos de propietario, archivo fuera de proyectos/logs | Integrar almacén de credenciales del SO |
| Claves en query string en APIs cloud | Medio | No se registran URLs completas en logs de la app | Revisar cabeceras/proxy en release comercial |
| Paquete sin Python/modelos embebidos | Medio | Guía de configuración y uso de Flask ya activo | Empaquetar Python embebido si se requiere instalador todo-en-uno |
| `exe`/`msi` sin validar | Medio | Script preparado y `app-image` probado | Instalar WiX y probar en VM limpia |
| Prueba en Windows limpio no ejecutada | Medio | Checklist documentada | Ejecutar antes de publicar release |
| Credenciales demo locales | Bajo (MVP local) | Configurables y documentadas | Sustituir por autenticación real con backend |
| Procesamiento de páginas grandes en memoria | Medio | Original/limpia a resolución completa por página | Miniaturas/carga perezosa si el rendimiento lo exige |
