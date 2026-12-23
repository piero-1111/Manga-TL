# MangaTL --- Documento de corrección, mejora e implementación

## Evolución hacia un editor modular y profesional para scanlation

**Documento para OpenCode**\
**Proyecto:** MangaTL\
**Base de análisis:** `Manga-TL-main.zip` proporcionado por el usuario\
**Objetivo:** evolucionar la aplicación existente sin reescribirla
innecesariamente ni romper las funciones que ya trabajan.

------------------------------------------------------------------------

# 1. Instrucción principal para OpenCode

Actúa como ingeniero de software senior encargado de evolucionar el
proyecto MangaTL existente.

Tu tarea NO es crear una aplicación nueva ni reemplazar la arquitectura
actual por otra desde cero. Debes inspeccionar primero el repositorio
real disponible en el entorno de trabajo, contrastarlo con este
documento y realizar cambios incrementales, pequeños, comprobables y
compatibles con el código existente.

## Reglas obligatorias

1.  **Inspecciona antes de modificar.** Lee `AGENTS.md`, los archivos
    `AGENTS.md` específicos de cada módulo, `README.md`, `pom.xml`, el
    árbol de fuentes y las pruebas existentes.
2.  **La versión local del repositorio es la fuente de verdad.** El ZIP
    utilizado para preparar este documento parece ser una instantánea
    incompleta: hay clases importadas o referenciadas que no aparecen en
    el archivo comprimido. No concluyas que esas clases no existen en el
    repositorio local ni las recrees antes de comprobarlo.
3.  **No elimines ni reemplaces funcionalidades existentes** de
    importación, OCR, traducción, inpainting, persistencia, navegación,
    exportación, autenticación o configuración.
4.  **No hagas una reescritura masiva.** Refactoriza por etapas y
    conserva APIs públicas cuando sea razonable. Si una API debe
    cambiar, crea una migración o adaptador y explica el motivo.
5.  **No inventes implementaciones de IA.** Reutiliza los proveedores y
    servicios existentes. Los nuevos motores deben ser
    interfaces/adaptadores reemplazables.
6.  **No bloquees el hilo JavaFX.** El procesamiento de imágenes, OCR,
    traducción, lectura/escritura de proyectos y exportación deben
    ejecutarse fuera del JavaFX Application Thread.
7.  **No modifiques directamente la imagen original.** La edición debe
    ser no destructiva.
8.  **No ocultes errores.** No conviertas excepciones en listas vacías
    ni resultados aparentemente válidos. Registra el error, conserva el
    estado anterior y presenta un mensaje comprensible.
9.  **No añadas dependencias pesadas sin justificación.** Antes de
    incorporar una librería gráfica o de IA, comprueba si las
    dependencias actuales permiten resolver el caso.
10. **No cambies el formato de proyecto sin versionado y migración.**
11. **No expongas Flask a la red.** El microservidor local debe seguir
    limitado a loopback.
12. **No almacenes API keys en texto plano** ni en archivos de proyecto,
    logs, repositorio o preferencias exportables.
13. **No declares una fase terminada hasta compilar, ejecutar las
    pruebas pertinentes y documentar cualquier limitación.**
14. Antes de cada fase, presenta un breve plan de archivos que se
    modificarán. Después, resume los cambios, comandos ejecutados,
    resultados y problemas pendientes.

Si el repositorio local contiene clases o implementaciones más recientes
que la instantánea analizada, adapta este plan a la realidad del código
y evita duplicar funcionalidades.

------------------------------------------------------------------------

# 2. Visión del producto

MangaTL debe evolucionar desde una herramienta de procesamiento y
corrección de traducciones hacia un **editor modular de scanlation
asistido por IA**.

El usuario debe poder:

-   Importar imágenes, PDF y CBZ.
-   Procesar una página o un capítulo.
-   Detectar texto mediante OCR.
-   Traducir usando proveedores locales o APIs configuradas por el
    usuario.
-   Limpiar automáticamente el texto original.
-   Corregir manualmente detecciones, traducciones y regiones de
    limpieza.
-   Crear y editar bloques de texto.
-   Ajustar tipografía y composición.
-   Guardar el proyecto y continuar posteriormente.
-   Exportar al formato original o a formatos de salida compatibles.

La experiencia debe ser progresiva: un usuario principiante puede
ejecutar el procesamiento automático y corregir traducciones; un usuario
avanzado puede abrir herramientas de edición detalladas cuando las
necesite.

**Principio de producto:** automatizar lo repetitivo, permitir
intervención precisa donde la IA falla y conservar siempre la
posibilidad de volver al original.

## Fuera del alcance inicial

No implementar todavía: - Colaboración multiusuario en tiempo real. -
Marketplace de modelos. - Red social o publicación de capítulos. -
Editor vectorial generalista comparable a Photoshop. - Un nuevo backend
web o sistema de cuentas si no es necesario para la fase de edición. -
Entrenamiento de modelos propios.

El primer objetivo es un excelente flujo de trabajo local para
scanlation.

------------------------------------------------------------------------

# 3. Estado de partida observado en la instantánea

La instantánea incluye una aplicación JavaFX/Maven y un microservidor
Python/Flask.

## 3.1 Tecnologías y componentes visibles

-   Java 21 y JavaFX 21 según `app/pom.xml`.
-   Maven como sistema de construcción.
-   Jackson para JSON.
-   PDFBox y Commons Compress para formatos.
-   Proveedores OCR Java visibles: MangaOCR, PaddleOCR, Google Vision y
    Azure Vision.
-   Proveedores de traducción visibles: DeepL, Google Translate y
    Ollama.
-   `FlaskClient` y `FlaskServerManager` para comunicación y ciclo de
    vida del microservidor.
-   Flask con endpoints documentados para salud, OCR japonés, OCR
    coreano e inpainting.
-   Interfaz principal de edición en `EditorScreen`.
-   Componentes visuales `ImageEditorPane` y `BubbleOverlay`.
-   Modelo `Bubble`.

## 3.2 Clases relevantes visibles

-   `com.mangatl.models.Bubble`
-   `com.mangatl.ui.screens.EditorScreen`
-   `com.mangatl.ui.components.ImageEditorPane`
-   `com.mangatl.ui.components.BubbleOverlay`
-   `com.mangatl.controllers.TranslationController`
-   `com.mangatl.services.FlaskClient`
-   `com.mangatl.services.FlaskServerManager`
-   `com.mangatl.providers.ocr.*`
-   `com.mangatl.providers.translation.*`
-   `flask/app.py`

La instantánea muestra un flujo existente de importación, navegación,
procesamiento de página, procesamiento por lotes, corrección de
traducciones, selección manual de regiones, autoguardado y exportación.
Verificar en el repositorio local la implementación completa y sus
dependencias antes de cambiarla.

## 3.3 Limitaciones de la instantánea

En el ZIP analizado no aparecen varios tipos importados o referenciados
desde las clases visibles, entre ellos:

-   `AppConfig`
-   `Page`, `PageState`, `Project`, `ProjectSummary`
-   `ExportService`, `ProjectStore`, `FormatHandlerFactory`
-   `BubbleRenderer`, `ImageUtils`
-   `InpaintingService`
-   Excepciones de formato, OCR, traducción e inpainting
-   `OcrProviderFactory`, `TranslationProviderFactory`
-   `OllamaModelService`, `LocalModelCatalog`, `LocalModelInfo`
-   `ocr_engine.py` e `inpainting.py`

Algunas de estas clases pueden existir en la copia local o haber sido
omitidas del ZIP. **No las recrees ni las sustituyas hasta comprobar el
repositorio de trabajo.**

La instantánea tampoco incluye pruebas Java/Python pese a que algunos
documentos mencionan suites de pruebas. Verificar el estado real.

## 3.4 Observaciones técnicas que deben validarse

1.  `Bubble` actualmente representa una región rectangular con texto
    original, traducción, `editedByUser` y `manual`. Es un modelo
    inicial razonable, pero no debe cargar con todas las
    responsabilidades de tipografía, máscara y limpieza.
2.  `BubbleOverlay` permite editar el texto mediante doble clic y un
    `TextField`; no se observa en esa implementación un sistema completo
    de arrastre, redimensionamiento ni propiedades tipográficas.
3.  `ImageEditorPane` ya gestiona imagen, overlays y selección
    rectangular manual. Reutilizarlo y ampliarlo; no crear otro lienzo
    paralelo.
4.  `EditorScreen` concentra bastantes responsabilidades: composición de
    interfaz, navegación, procesamiento, guardado, exportación y
    refresco. Refactorizar gradualmente hacia controladores/servicios de
    responsabilidad acotada.
5.  `TranslationController` realiza OCR, inpainting y traducción
    secuencial. La traducción visible se ejecuta globo por globo.
    Diseñar una futura operación contextual por página, pero conservar
    la asociación individual entre texto y región.
6.  `flask/app.py` valida solicitudes, limita tamaño y restringe el
    acceso a localhost. Mantener estas protecciones.
7.  El endpoint `/inpaint` de la documentación recibe rectángulos de
    burbujas. La futura arquitectura debe permitir máscaras de forma más
    precisa, pero mantener compatibilidad mediante una versión de
    contrato o una extensión retrocompatible.
8.  El `AGENTS.md` de la instantánea dice que `flask/venv/` está
    versionado y que faltan archivos en `server/` y `web/`. No
    introducir esos componentes en el alcance del editor si no son
    necesarios.

------------------------------------------------------------------------

# 4. Arquitectura objetivo

Mantener JavaFX como interfaz de escritorio y Python/Flask como servicio
local de visión artificial, salvo que la inspección del repositorio
demuestre una razón concreta para otro enfoque.

Separar responsabilidades de esta manera:

``` text
com.mangatl
├── models
│   ├── Bubble                 # compatibilidad/migración
│   ├── Page
│   ├── Project
│   ├── PageDocument           # nuevo documento editable
│   ├── TextBlock              # nuevo elemento de texto
│   ├── TextStyle              # propiedades tipográficas
│   ├── Region                 # geometría reutilizable
│   ├── CleaningMask           # máscara de limpieza
│   ├── Layer                  # abstracción de capa
│   └── ProcessingMetadata     # proveedor, fecha, estado, etc.
├── editor
│   ├── commands               # undo/redo
│   ├── tools                  # selección, texto, región, máscara
│   ├── selection              # selección y transformación
│   └── state                  # estado del editor
├── rendering
│   ├── PageRenderer
│   ├── TextRenderer
│   ├── OverlayRenderer
│   └── CoordinateMapper
├── services
│   ├── ProjectStore
│   ├── ExportService
│   ├── InpaintingService
│   └── ...
├── controllers
│   ├── EditorController
│   └── TranslationController
└── ui
    ├── components
    └── screens
```

Este árbol es orientativo. Antes de crear paquetes, comprueba los
existentes y adapta nombres y ubicación a las convenciones reales. Evita
crear capas de abstracción que solo reenvíen llamadas sin aportar
responsabilidad.

## 4.1 Separación de responsabilidades

### Modelo de documento

Representa qué contiene la página y sus propiedades. No debe depender de
JavaFX.

### Motor de renderizado

Convierte el documento en una vista rasterizada o en overlays visuales.
Debe poder generar una previsualización y una imagen exportable con
resultados coherentes.

### Motor de edición

Gestiona herramientas, selección, transformaciones, comandos y cambios
en el documento. No debe ejecutar OCR ni traducciones directamente.

### Motor de procesamiento

Coordina OCR, traducción, limpieza e inpainting. Debe devolver
resultados estructurados que el editor pueda revisar y modificar.

### Persistencia

Guarda el documento editable, recursos, configuración y versión del
esquema. No debe depender de controles JavaFX.

### Interfaz

Muestra el estado y transmite acciones a controladores. No debe contener
lógica de negocio ni manipular directamente archivos del proyecto.

------------------------------------------------------------------------

# 5. Modelo de datos editable

La evolución debe ser incremental. No eliminar `Bubble` de golpe.

## 5.1 PageDocument

Cada página debe tener un documento editable asociado a la imagen
original.

Campos conceptuales:

-   `id`
-   `schemaVersion`
-   `pageId`
-   `originalImageReference`
-   `layers`
-   `textBlocks`
-   `regions`
-   `cleaningMasks`
-   `processingMetadata`
-   `createdAt`
-   `updatedAt`

El modelo no debe almacenar innecesariamente varias copias grandes de la
misma imagen en JSON. Usar referencias a recursos dentro del proyecto y
archivos binarios separados cuando sea apropiado.

## 5.2 TextBlock

Un bloque de texto no debe ser sinónimo de un globo físico. Puede
representar diálogo, narración, pensamiento, efecto sonoro o texto
ambiental.

Propiedades conceptuales:

-   ID estable.
-   Texto original OCR.
-   Texto traducido.
-   Idioma de origen y destino.
-   Geometría/posición del texto.
-   Tipo/clasificación, si se conoce.
-   Estado: detectado, traducido, editado, pendiente de revisión o
    aprobado.
-   Indicador de edición manual.
-   Referencia a región de origen.
-   Estilo tipográfico.
-   Rotación.
-   Alineación.
-   Ajuste de línea.
-   Visibilidad y bloqueo.
-   Metadatos de procedencia del OCR/traducción.

No inventar una clasificación automática si el proveedor no la
proporciona. Permitir valor desconocido.

## 5.3 Region

Representa geometría en coordenadas de imagen original.

Debe soportar inicialmente: - Rectángulo. - Polígono opcional preparado
para uso futuro.

Guardar coordenadas en píxeles de la imagen original o en un sistema
normalizado claramente documentado. No guardar coordenadas de pantalla.

Validar que la geometría tenga dimensiones positivas y se mantenga
dentro de los límites de la imagen.

## 5.4 CleaningMask

Debe ser independiente del bloque de texto.

Propiedades conceptuales: - ID. - Geometría o referencia a mapa de bits
de máscara. - Tipo de máscara. - Estado. - Origen: automático o
manual. - Parámetros usados para generar la limpieza. - Referencia al
bloque/región relacionado, si existe.

Una región OCR, una máscara de limpieza y el área de colocación del
texto traducido pueden ser distintas. No asumir que un rectángulo OCR es
el contorno exacto del globo.

## 5.5 TextStyle

Propiedades iniciales: - Familia de fuente. - Tamaño. - Color. -
Negrita. - Cursiva. - Alineación horizontal. - Alineación vertical. -
Interlineado. - Espaciado entre caracteres. - Márgenes internos. -
Rotación.

Usar valores por defecto seguros y fuentes instaladas o incluidas
legalmente. Si una fuente no está disponible, usar fallback y avisar al
usuario.

## 5.6 Compatibilidad con Bubble

Crear un adaptador o una conversión explícita entre `Bubble` y el nuevo
`TextBlock`/`Region`.

Requisitos: - Los proyectos existentes deben abrirse. - No perder texto
original ni traducción. - Mantener ID cuando sea posible. - Conservar
flags `manual` y `editedByUser`. - No convertir automáticamente el
rectángulo de OCR en máscara de limpieza definitiva. - Añadir
`schemaVersion` al proyecto y migraciones deterministas. - Guardar una
copia de seguridad antes de una migración destructiva.

------------------------------------------------------------------------

# 6. Sistema de coordenadas y lienzo

Este componente es crítico.

## 6.1 Coordenadas

Todas las operaciones de edición deben convertirse entre: - Coordenadas
de imagen original. - Coordenadas del lienzo JavaFX. - Coordenadas del
viewport/zoom.

Crear una única abstracción `CoordinateMapper` (o nombre coherente con
el proyecto) para: - Imagen a pantalla. - Pantalla a imagen. -
Conversión de rectángulos. - Conversión de puntos. - Cálculo de escala y
offset. - Tratamiento del letterboxing por `ImageView.preserveRatio`.

No duplicar fórmulas de escala en `ImageEditorPane`, overlays y
herramientas.

## 6.2 Interacciones mínimas del lienzo

Implementar por etapas: 1. Seleccionar elemento con clic. 2. Mostrar
borde/handles de selección. 3. Arrastrar para mover. 4. Redimensionar
con handles. 5. Mantener límites razonables. 6. Zoom y desplazamiento
sin modificar coordenadas del documento. 7. Distinguir clic, doble clic
y arrastre. 8. Permitir cancelar una operación en curso con Escape. 9.
Evitar que el modo de selección manual OCR interfiera con la herramienta
activa.

El lienzo debe tener modos/herramientas explícitos, por ejemplo: -
Select. - Text. - Region. - Mask Brush. - Mask Eraser. - Pan/Hand.

No activar varias herramientas incompatibles simultáneamente.

## 6.3 Rendimiento

-   Evitar reconstruir todos los nodos JavaFX en cada movimiento del
    ratón.
-   Actualizar el elemento seleccionado durante el drag y confirmar el
    comando al soltar.
-   Debounce para refrescos costosos.
-   No renderizar páginas fuera de pantalla salvo que se necesite.
-   Mantener imágenes originales a resolución completa para exportación;
    la vista puede usar una versión escalada.
-   Liberar recursos y listeners al cambiar de página/proyecto.

------------------------------------------------------------------------

# 7. Herramientas de edición

## Fase de edición 1: texto y selección

Implementar primero: - Seleccionar bloque de texto. - Mover bloque. -
Redimensionar caja. - Editar contenido. - Cambiar familia y tamaño de
fuente. - Negrita/cursiva. - Color. - Alineación. - Interlineado. -
Rotación básica. - Crear bloque manual. - Eliminar bloque con
confirmación o comando reversible. - Duplicar bloque. - Ajustar texto
automáticamente dentro de la caja.

El panel de propiedades debe actualizarse según el elemento
seleccionado.

La edición desde el panel lateral y desde el lienzo debe modificar el
mismo modelo y refrescarse mutuamente.

## Fase de edición 2: regiones

-   Crear región rectangular manual.
-   Mover y redimensionar región.
-   Eliminar detección incorrecta.
-   Editar texto OCR original sin sobrescribir el historial de
    traducción.
-   Añadir texto no detectado.
-   Marcar detección como ignorada.
-   Preparar polígonos, pero no implementar un editor poligonal completo
    si retrasa el MVP.

## Fase de edición 3: limpieza manual

Mantener la limpieza automática existente.

Añadir: - Máscara manual con pincel. - Borrador de máscara. - Ajuste de
tamaño de pincel. - Visualización de máscara superpuesta. -
Limpiar/reconstruir solo región seleccionada. - Vista antes/después. -
Restaurar región original.

La máscara debe editarse de forma no destructiva. Guardar sus datos
dentro del proyecto. El resultado de inpainting debe poder regenerarse.

No usar el texto traducido como máscara. No borrar la imagen original.

## Fase de edición 4: capas

Implementar un modelo sencillo de capas: - Original (bloqueada y no
destructiva). - Limpieza/reconstrucción. - Texto traducido. - Elementos
manuales/efectos.

Cada capa debe poder mostrarse/ocultarse. Bloquear/desbloquear cuando
tenga sentido.

No crear un sistema generalista de composición avanzada. Mantenerlo
específico para páginas de manga.

------------------------------------------------------------------------

# 8. Renderizado y exportación

El resultado mostrado en la vista previa debe coincidir con el
exportado.

Crear o consolidar un renderer independiente de JavaFX UI, que reciba el
documento y la imagen base y genere el resultado final.

Requisitos: - Renderizar textos con el mismo estilo usado en la
previsualización. - Aplicar limpieza antes de dibujar texto. - Respetar
orden de capas. - Respetar rotación, alineación, márgenes y ajuste de
línea. - Mantener resolución original. - No sobrescribir el original. -
Exportar PNG/JPEG según formato y opciones. - Mantener exportación
PDF/CBZ existente. - Conservar orden de páginas. - Mostrar errores de
exportación concretos.

No exportar desde una captura de pantalla del lienzo JavaFX: exportar
desde el modelo/documento y renderer a resolución original.

------------------------------------------------------------------------

# 9. Undo / Redo

Implementar un patrón de comandos.

Comandos iniciales: - `AddTextBlockCommand` - `DeleteTextBlockCommand` -
`EditTextCommand` - `MoveElementCommand` - `ResizeElementCommand` -
`ChangeTextStyleCommand` - `AddRegionCommand` - `DeleteRegionCommand` -
`ModifyCleaningMaskCommand` - `ToggleLayerVisibilityCommand`

Requisitos: - `execute()` y `undo()` deben restaurar exactamente el
estado relevante. - Agrupar movimiento continuo en una sola acción al
soltar el ratón. - No crear un comando por cada píxel de movimiento. -
Mantener un límite configurable de historial para controlar memoria. -
Marcar el proyecto como modificado cuando se ejecuta una operación. - No
borrar el historial antes de que el guardado sea consistente. - Definir
cómo se comporta el historial tras guardar, cambiar de página o
reprocesar.

Para máscaras grandes, no almacenar una copia completa de la imagen por
comando. Guardar cambios compactos o snapshots de máscara cuando sea
necesario.

------------------------------------------------------------------------

# 10. Pipeline de procesamiento

Conservar los proveedores actuales y separar cada fase.

Pipeline lógico:

``` text
Imagen original
    |
    v
OCR
    |
    v
Normalización de detecciones
    |
    +----> TextBlocks + Regions
    |
    v
Traducción contextual
    |
    +----> Translation por bloque
    |
    v
Generación de CleaningMasks
    |
    v
Inpainting
    |
    +----> CleaningLayer / imagen reconstruida
    |
    v
Renderizado de textos
    |
    v
Vista previa editable
```

## 10.1 No asumir que todas las etapas son indivisibles

Permitir: - Ejecutar OCR sin traducir. - Volver a traducir un bloque. -
Traducir todos los bloques pendientes. - Reprocesar solo una región de
limpieza. - Volver a renderizar después de un cambio tipográfico sin
ejecutar IA. - Mantener ediciones manuales al volver a procesar.

## 10.2 Protección de cambios manuales

Al reprocesar una página: - No sobrescribir traducciones marcadas como
editadas manualmente sin confirmación. - No eliminar bloques añadidos
manualmente. - No perder estilos ni posiciones ajustadas por el
usuario. - Mostrar conflictos entre detecciones nuevas y elementos
existentes. - Permitir aceptar/rechazar detecciones nuevas.

## 10.3 Traducción contextual

La implementación actual visible traduce bloques individualmente.
Diseñar una interfaz opcional para traducción contextual por página o
grupo de bloques.

El proveedor debe recibir: - Texto actual. - Idioma origen/destino. -
Contexto limitado de la página/capítulo. - Glosario del proyecto. - IDs
estables para mapear resultados.

La respuesta debe mapearse de vuelta a cada bloque sin perder el orden
ni la identidad. Si el proveedor falla, conservar las traducciones
anteriores y mostrar el error.

No exigir un proveedor de IA multimodal para que funcione la edición
básica.

------------------------------------------------------------------------

# 11. Persistencia y proyectos

El proyecto ya dispone de una mecánica de persistencia según la
descripción del usuario y el flujo visible en `EditorScreen`.
**Inspeccionar el código real antes de cambiar el formato.**

Objetivos: - Guardar documento editable. - Guardar máscaras y recursos
de limpieza. - Guardar estilos y capas. - Guardar estado de página. -
Guardar configuración de idioma y proveedor sin secretos. - Guardar
metadatos de procesamiento. - Mantener originales o referencias seguras
a ellos. - Recuperar sesión y página activa. - Guardar automáticamente
sin bloquear UI.

## Requisitos de robustez

-   Guardado atómico: escribir temporal y reemplazar al completar.
-   Evitar corrupción si la aplicación se cierra durante guardado.
-   Serialización versionada.
-   Validar datos al cargar.
-   Manejar referencias a recursos inexistentes.
-   Mostrar advertencias y permitir recuperación.
-   No guardar API keys en el proyecto.
-   Mantener compatibilidad con proyectos anteriores.

Antes de cambiar `ProjectStore`, documentar el formato actual y crear
pruebas de ida y vuelta: guardar, cargar y comparar.

------------------------------------------------------------------------

# 12. Diseño de interfaz: editor profesional modular

Conservar la identidad visual y la distribución de MangaTL en la medida
de lo posible.

## Distribución sugerida

-   Barra superior: proyecto, guardar, deshacer, rehacer, procesar,
    exportar.
-   Barra de herramientas contextual: selección, texto, región, pincel,
    borrador, mano.
-   Zona central: lienzo original y lienzo de resultado, con opción de
    vista dividida o una sola página.
-   Panel lateral derecho: propiedades del elemento seleccionado.
-   Panel inferior o lateral plegable: lista de textos/detecciones y
    estado.

No obligar al usuario a mostrar todos los paneles. Permitir plegar
paneles y recordar su estado.

## Interacción progresiva

-   Modo básico: OCR/traducción y corrección de textos.
-   Modo avanzado: capas, geometrías, limpieza manual y propiedades
    detalladas.

No crear dos editores distintos. Debe ser el mismo editor con
herramientas y paneles contextuales.

## Estados visibles

Distinguir claramente: - Sin procesar. - OCR completado. - Traducción
pendiente. - Traducción completada. - Limpieza pendiente. -
Procesamiento fallido. - Modificado manualmente. - Revisión pendiente. -
Aprobado.

No usar un único estado `APPROVED` para representar etapas diferentes si
el modelo actual puede evolucionar de manera compatible.

------------------------------------------------------------------------

# 13. Arquitectura de proveedores y configuración

Mantener interfaces para OCR y traducción.

Para cada proveedor: - Identificador estable. - Nombre visible. -
Capacidades declaradas. - Idiomas admitidos cuando se conozcan. -
Soporte de imagen/contexto si aplica. - Validación de configuración. -
Errores tipados. - Timeout y cancelación cuando sea viable.

La selección de proveedor debe estar desacoplada del editor.

## API keys

-   Usar almacén seguro del sistema operativo cuando sea posible.
-   Si el proyecto actual ya tiene una estrategia de cifrado, auditarla
    antes de sustituirla.
-   No incluir secretos en JSON de proyecto, logs, crash reports ni
    exportaciones.
-   Ofrecer prueba de conexión sin revelar la clave.
-   Permitir eliminar/reemplazar credenciales.
-   No registrar cuerpos HTTP que contengan claves.

## Modelos locales

-   Mostrar requisitos y tamaño antes de descargar.
-   Permitir seleccionar carpeta de modelos.
-   Verificar integridad tras descarga.
-   Informar si falta espacio.
-   No descargar modelos automáticamente sin consentimiento.
-   No asumir que todos los equipos tienen GPU dedicada.
-   Mantener los modelos opcionales y no obligatorios para usar el
    editor.

------------------------------------------------------------------------

# 14. Seguridad, rutas y distribución

## Rutas

Buscar rutas absolutas de desarrollo, rutas a perfiles personales y
dependencias del directorio actual.

Usar `AppConfig` o el mecanismo de configuración existente para
resolver: - Directorio de instalación. - Directorio de datos de
usuario. - Directorio de proyectos. - Directorio de modelos. - Recursos
del microservidor.

No guardar datos de usuario dentro de `Program Files` ni dentro del
directorio de instalación si puede no tener permisos de escritura.

## Flask

-   Mantener bind en loopback.
-   Mantener validación de origen local.
-   Validar tamaño y formato de payload.
-   Validar coordenadas y dimensiones contra tamaño de imagen.
-   No ejecutar rutas ni comandos recibidos desde el cliente.
-   No exponer el servidor en `0.0.0.0`.
-   Definir shutdown limpio.
-   Comprobar disponibilidad de motores con `/health`.

## Distribución

La aplicación debe poder instalarse en otro Windows sin depender de las
rutas de desarrollo del autor.

Inspeccionar `jpackage`, empaquetado de Python y estrategia actual. No
implementar empaquetado nuevo dentro de la primera fase del editor salvo
que sea un bloqueo real.

No incluir `venv/`, `target/`, cachés ni modelos pesados en el
repositorio salvo decisión explícita de distribución.

------------------------------------------------------------------------

# 15. Plan de implementación por fases

No ejecutar todas las fases en una sola modificación. Cada fase debe
compilar, probarse y quedar documentada antes de continuar.

## Fase 0 --- Auditoría y línea base

**Objetivo:** conocer el estado real antes de tocar código.

Tareas: 1. Inspeccionar el árbol completo. 2. Leer instrucciones de
agentes. 3. Identificar clases existentes y faltantes. 4. Revisar modelo
`Page`, `Project`, persistencia, exportación y renderer. 5. Revisar
dependencias Maven y Python. 6. Ejecutar build y pruebas actuales. 7.
Registrar fallos preexistentes. 8. Identificar rutas absolutas y
secretos accidentales. 9. Dibujar dependencias principales.

Entregable: `docs/architecture/current-state.md`.

No hacer refactorizaciones en esta fase.

## Fase 1 --- Modelo editable y compatibilidad

**Objetivo:** representar elementos editables sin romper proyectos.

Tareas: 1. Definir `PageDocument`. 2. Definir `TextBlock`. 3. Definir
`TextStyle`. 4. Definir `Region`. 5. Definir `CleaningMask` o estructura
equivalente. 6. Definir relación de capas mínima. 7. Crear adaptador
desde `Bubble`. 8. Añadir `schemaVersion`. 9. Implementar migración de
proyectos existentes. 10. Añadir pruebas de serialización/migración.

Criterios de aceptación: - Proyecto antiguo abre sin pérdida de
textos. - Proyecto nuevo guarda/carga todos los campos. - El modelo no
depende de JavaFX. - Los IDs se mantienen estables. - Una región OCR no
se convierte implícitamente en máscara. - No se modifica la imagen
original.

## Fase 2 --- Motor de coordenadas y selección

**Objetivo:** convertir el lienzo existente en un editor interactivo.

Tareas: 1. Implementar `CoordinateMapper`. 2. Reutilizar
`ImageEditorPane`. 3. Implementar selección de elemento. 4. Mostrar
handles de selección. 5. Implementar arrastre/movimiento. 6. Implementar
redimensionamiento. 7. Añadir límites y validaciones. 8. Mantener
zoom/fit sin alterar coordenadas. 9. Separar herramienta activa de
selección manual OCR. 10. Añadir pruebas unitarias de conversiones
geométricas y pruebas manuales de interacción.

Criterios: - La selección coincide con el elemento real en distintas
escalas. - El movimiento se guarda en coordenadas de imagen. - El
redimensionamiento no genera valores negativos ni regiones fuera de la
imagen. - Cambiar tamaño de ventana no desplaza elementos. - El modo OCR
manual sigue funcionando.

## Fase 3 --- Editor tipográfico

**Objetivo:** convertir bloques traducidos en elementos de texto
editables.

Tareas: 1. Panel contextual de propiedades. 2. Edición de texto. 3.
Familia/tamaño/color de fuente. 4. Negrita/cursiva. 5. Alineación. 6.
Interlineado. 7. Rotación. 8. Ajuste automático de línea. 9. Creación y
eliminación de bloques. 10. Actualización sincronizada entre panel
lateral y lienzo.

Criterios: - El texto se puede editar desde panel o lienzo. - Se puede
mover y redimensionar. - Los cambios se reflejan en preview. - Guardar y
reabrir conserva estilos. - Exportación usa los mismos estilos. - Las
fuentes no disponibles generan fallback comprensible.

## Fase 4 --- Undo/Redo

**Objetivo:** que cada edición sea reversible.

Tareas: 1. Crear interfaz de comando. 2. Implementar historial por
documento/página. 3. Integrar añadir, eliminar, editar, mover y
redimensionar. 4. Integrar cambios tipográficos. 5. Agrupar drag en una
operación. 6. Añadir botones y atajos Ctrl+Z/Ctrl+Y. 7. Marcar proyecto
dirty correctamente.

Criterios: - Undo revierte exactamente la última operación. - Redo la
reaplica. - Un drag completo genera un solo comando. -
Guardado/reapertura no produce estados inconsistentes. - El historial
tiene límite razonable de memoria.

## Fase 5 --- Limpieza no destructiva

**Objetivo:** dar control manual sobre el inpainting existente.

Tareas: 1. Inspeccionar implementación real de `InpaintingService` y
Flask. 2. Definir formato de máscara. 3. Mantener contrato actual para
rectángulos. 4. Añadir soporte opcional para máscara rasterizada o
polígonos. 5. Crear herramienta de pincel y borrador. 6. Mostrar overlay
de máscara. 7. Guardar máscara en proyecto. 8. Reprocesar región
seleccionada. 9. Restaurar resultado anterior. 10. Comparación
antes/después.

Criterios: - El original nunca cambia. - La máscara se persiste y
restaura. - La limpieza se puede repetir. - Un error no elimina el
resultado previo. - Los rectángulos existentes siguen funcionando.

## Fase 6 --- Capas y renderer unificado

**Objetivo:** garantizar coherencia entre edición, preview y
exportación.

Tareas: 1. Consolidar renderer independiente de UI. 2. Definir orden de
capas. 3. Mostrar/ocultar capas. 4. Bloquear capa original. 5.
Renderizar textos con estilos. 6. Renderizar a resolución original. 7.
Integrar exportación existente. 8. Añadir pruebas de renderizado.

Criterios: - Preview y exportación coinciden visualmente. - El exportado
conserva resolución. - Ocultar capa afecta preview y exportación según
configuración. - El original se mantiene intacto. - El render no depende
de una captura del control JavaFX.

## Fase 7 --- Flujo de trabajo de scanlation

**Objetivo:** mejorar la productividad de un capítulo completo.

Tareas: 1. Estado por bloque y por página. 2. Filtro de
pendientes/errores. 3. Glosario del proyecto. 4. Traducción contextual
opcional. 5. Reprocesamiento selectivo. 6. Protección de modificaciones
manuales. 7. Detección de textos sin traducir. 8. Detección de
desbordamiento. 9. Navegación entre incidencias. 10. Procesamiento por
lotes con cancelación segura.

Criterios: - Las ediciones manuales sobreviven al reprocesamiento. - Los
resultados se asocian al ID correcto. - Una página fallida no interrumpe
ni corrompe el resto. - El usuario puede reintentar solo lo necesario.

## Fase 8 --- Distribución y preparación comercial

**Objetivo:** que la aplicación sea instalable y mantenible por
terceros.

Tareas: 1. Revisar rutas. 2. Revisar almacenamiento de credenciales. 3.
Revisar empaquetado Java/Python. 4. Revisar dependencias opcionales. 5.
Documentar requisitos de modelos. 6. Preparar instalador de prueba. 7.
Probar en Windows limpio. 8. Crear guía de usuario y solución de
problemas.

No añadir sistema de licencias nuevo sin auditar primero el existente.

------------------------------------------------------------------------

# 16. Pruebas obligatorias

Crear pruebas donde no existan. No limitarse a probar manualmente.

## Modelo y persistencia

-   Crear documento.
-   Serializar/deserializar.
-   Migrar un proyecto anterior.
-   Recuperar IDs.
-   Manejar campo opcional ausente.
-   Manejar archivo de proyecto corrupto.
-   Guardado atómico.

## Coordenadas

-   Conversión imagen-pantalla y pantalla-imagen.
-   Imagen con proporción distinta al panel.
-   Zoom.
-   Redimensionamiento de ventana.
-   Límites de página.
-   Rectángulos de tamaño mínimo.

## Editor

-   Seleccionar.
-   Mover.
-   Redimensionar.
-   Editar texto.
-   Crear/eliminar bloque.
-   Undo/Redo.
-   Sincronización panel/lienzo.

## Procesamiento

-   OCR devuelve cero detecciones.
-   OCR falla.
-   Traducción falla.
-   Inpainting falla.
-   Reprocesamiento conserva ediciones manuales.
-   Cancelación.
-   Página grande.
-   Varias páginas.

## Exportación

-   Imagen individual.
-   PDF.
-   CBZ.
-   Orden de páginas.
-   Resolución.
-   Estilos.
-   Original preservado.

## Flask

-   `/health`.
-   Payload inválido.
-   Base64 inválido.
-   Coordenadas inválidas.
-   Request no local rechazado.
-   Motor no instalado devuelve error adecuado.
-   Inpainting devuelve imagen válida.

------------------------------------------------------------------------

# 17. Restricciones de rendimiento y hardware

El producto debe funcionar en equipos modestos.

-   No cargar todas las páginas a resolución completa simultáneamente.
-   Usar miniaturas para navegación.
-   Cargar la página actual a resolución adecuada.
-   Evitar duplicar imágenes grandes en memoria.
-   Ejecutar IA y operaciones pesadas fuera del hilo JavaFX.
-   Permitir cancelar trabajos cuando sea seguro.
-   Mostrar progreso real por etapa.
-   No exigir GPU dedicada para editar manualmente.
-   No descargar modelos sin consentimiento.
-   Liberar recursos de páginas cerradas.

El editor debe seguir siendo útil aunque el usuario no tenga ningún
modelo local instalado o no configure una API.

------------------------------------------------------------------------

# 18. Prioridad de producto: qué debe quedar primero

El primer MVP profesional debe incluir únicamente:

1.  Modelo editable y migración.
2.  Selección de elementos.
3.  Mover y redimensionar bloques.
4.  Edición tipográfica.
5.  Crear/eliminar bloques manuales.
6.  Undo/Redo.
7.  Guardado y reapertura.
8.  Preview/exportación coherentes.

Después se implementan pinceles, máscaras y herramientas avanzadas de
limpieza.

No empezar por colaboración, marketplace, modelos nuevos ni rediseño
visual completo.

------------------------------------------------------------------------

# 19. Protocolo de trabajo de OpenCode

Trabaja en ciclos cortos.

Para cada fase:

1.  Resume el estado actual relevante.
2.  Lista archivos que planeas modificar/crear.
3.  Explica riesgos de compatibilidad.
4.  Implementa solo el alcance de esa fase.
5.  Ejecuta compilación y pruebas.
6.  Corrige regresiones.
7.  Actualiza documentación.
8.  Entrega resumen de cambios y resultados.

No continúes automáticamente a la siguiente fase si la actual falla.

No uses cambios masivos de formato ni renombres indiscriminadamente.

No borres clases antiguas hasta verificar que no tienen referencias y
que existe una migración funcional.

No cambies el idioma de la interfaz de forma accidental. Mantén las
convenciones de idioma ya existentes.

## Primera tarea concreta

Comienza exclusivamente con la **Fase 0 --- Auditoría y línea base**.

No implementes todavía el editor nuevo.

Al finalizar, entrega: - Árbol real del proyecto. - Lista de clases y
servicios que intervienen en el flujo actual. - Diagrama del flujo
actual de importación/procesamiento/renderizado/guardado/exportación. -
Dependencias entre JavaFX, Flask y proveedores. - Clases faltantes o
referencias rotas, si existen realmente en el repositorio local. -
Resultado de `mvn test` y `mvn package` o explicación precisa de por qué
no pudieron ejecutarse. - Estado de pruebas Python. - Riesgos y deuda
técnica priorizados. - Plan de archivos para la Fase 1.

Espera confirmación antes de implementar la Fase 1.

------------------------------------------------------------------------

# 20. Definición de éxito

MangaTL habrá alcanzado el objetivo inicial cuando un usuario pueda:

1.  Abrir un manga en imagen, PDF o CBZ.
2.  Procesar una página automáticamente.
3.  Corregir OCR y traducción.
4.  Seleccionar un texto en el lienzo.
5.  Moverlo, redimensionarlo y cambiar su tipografía.
6.  Añadir un texto que el OCR no detectó.
7.  Deshacer y rehacer las modificaciones.
8.  Guardar el proyecto, cerrar la aplicación y reabrirlo sin perder
    cambios.
9.  Exportar el capítulo con el mismo resultado que observa en pantalla.
10. Seguir usando las herramientas manuales aunque no tenga modelos de
    IA disponibles.

**Resultado esperado:** una aplicación de escritorio local, modular y
especializada en scanlation, con automatización por IA y control manual
preciso, construida sobre el proyecto MangaTL existente.
