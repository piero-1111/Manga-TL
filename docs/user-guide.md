# Guía de usuario — Editor de scanlation

Esta guía describe el uso diario del editor de MangaTL: abrir un capítulo,
procesar y corregir páginas, editar tipografía, controlar la limpieza, trabajar
con capas, guardar/reanudar proyectos y exportar.

## 1. Inicio

1. Arrancar la aplicación (`mvn javafx:run` en desarrollo o el ejecutable del
   paquete Windows).
2. Pulsar **Open Editor** en la pantalla de bienvenida (no requiere cuenta) o
   iniciar sesión con el flujo local de demostración. Las credenciales demo son
   configurables y son solo para el MVP local.
3. En el editor, **Open** permite cargar una imagen (PNG/JPG/JPEG/BMP/GIF), un
   PDF o un CBZ/ZIP con páginas JPG/PNG/WebP.

La barra de estado inferior muestra el proyecto, la página actual, el estado y
los mensajes de cada operación. La vista central tiene dos columnas: original a
la izquierda y vista renderizada (preview) a la derecha.

## 2. Idiomas y procesamiento

1. Elegir idioma origen (**Japanese** o **Korean**) y destino (**Spanish** o
   **English**) en la barra superior.
2. **Translate Page** procesa la página actual: OCR → inpainting → traducción
   → documento editable. La primera vez crea los bloques; si la página ya tenía
   trabajo, reprocesa de forma selectiva.
3. **Translate All** recorre las páginas pendientes en orden. Las páginas ya
   traducidas no se retraducen. **Cancel** detiene el lote al terminar la
   página en curso; las páginas restantes quedan pendientes y las ya procesadas
   se conservan.
4. Si una página falla, el lote continúa con las demás. La página fallida queda
   marcada con estado `ERROR` y una nota con el motivo, sin modificar su
   contenido previo.

### Protección del trabajo manual al reprocesar

Al reprocesar una página:

- Los bloques editados manualmente, manuales o ya traducidos conservan texto,
  estilo, geometría, estado e ID.
- Los bloques pendientes conservan su ID, posición y estilo y reciben la nueva
  traducción.
- Los bloques nuevos detectados por OCR se añaden con ID estable (`auto-…` o el
  ID del OCR).
- Las capas, máscaras de limpieza, metadatos, glosario y documento se
  conservan.
- Si OCR detecta un texto distinto en un bloque protegido, el bloque no se
  sobrescribe y el conflicto se registra en el resultado/nota de la página.
- Si no hay detecciones OCR, no se traduce nada ni se llama al proveedor.
- Un fallo de OCR, traducción o inpainting deja la página original intacta.

## 3. Selección manual de texto omitido (último recurso)

Si el OCR automático no detecta un texto:

1. Activar **Select Missed Text** o elegir la herramienta **Region**.
2. Arrastrar un rectángulo sobre la zona en la página original.
3. MangaTL recorta exactamente esa región, ejecuta OCR solo ahí, une el texto
   detectado, limpia la zona y traduce únicamente el texto nuevo.
4. Se crea un bloque manual con ID `manual-…`. Los bloques existentes de la
   página no se modifican ni se retraducen.

Si la región es demasiado pequeña (< 4×4 px) o el OCR no encuentra texto, se
muestra un error o se crea un bloque manual vacío para editar a mano.

## 4. Herramientas del lienzo

Selector **Tool** en la barra superior:

| Herramienta | Uso |
| --- | --- |
| **Select** | Clic para seleccionar un bloque; arrastrar para moverlo; arrastrar los tiradores de las esquinas para redimensionar. Una operación de arrastre genera un solo comando de undo. |
| **Add Text** | Arrastrar un rectángulo en la página traducida para crear un bloque de texto nuevo. |
| **Region** | Igual que la selección manual de OCR sobre la página original. |
| **Mask Brush** | Pintar sobre la página original para crear una máscara de limpieza manual. |
| **Mask Eraser** | Pintar sobre la máscara para restaurar los píxeles originales de la zona. |
| **Pan** | Arrastrar para desplazar la vista. `Ctrl` + rueda hace zoom sin alterar las coordenadas del documento. |

Los límites de página se aplican al mover/redimensionar: no se generan anchos o
altos negativos ni bloques fuera de la imagen. Los gestos se convierten a
coordenadas reales de imagen mediante `CoordinateMapper`, por lo que funcionan
igual con cualquier zoom, pan o tamaño de ventana.

## 5. Edición tipográfica

Al seleccionar un bloque se habilita el panel **Properties**:

- **Font**: familia instalada en el sistema y tamaño (0 = ajuste automático).
  Si una fuente no está disponible se usa un fallback comprensible sin fallar.
- **Color**: hexadecimal `#RRGGBB` (por defecto negro `#000000`).
- **Bold** / **Italic**.
- **Align**: `center`, `left`, `right`.
- **Spacing**: multiplicador de interlineado (0,8–2,5).
- **Rotation**: rotación en grados alrededor del centro del bloque.
- **Auto Fit**: vuelve a tamaño 0 (ajuste automático).
- **Add Block**, **Duplicate**, **Delete**.
- **Retranslate**: retraduce solo el bloque seleccionado con contexto/glosario
  si el proveedor lo soporta. Si falla, conserva la traducción anterior.

También se puede editar el texto directamente con doble clic sobre el bloque en
la página traducida (editor inline) o desde la lista lateral. El panel
contextual y el lienzo se sincronizan con el mismo modelo.

**Ajuste de línea:** el renderer reduce la fuente hasta que el texto cabe; si
no cabe ni en el tamaño mínimo, marca desbordamiento y la incidencia aparece en
la lista de incidencias.

## 6. Undo / Redo

El historial es por página e incluye:

- Crear/eliminar bloque y región manual.
- Editar texto.
- Mover y redimensionar (un arrastre = un comando).
- Cambios de estilo, fuente, color, alineación, interlineado y rotación.
- Añadir/eliminar máscaras, modificar máscaras (pincel/borrador) y cambiar
  visibilidad de capas.

Botones **Undo** / **Redo** y atajos `Ctrl+Z` / `Ctrl+Y` (`Ctrl+Shift+Z` también
rehace), ignorados mientras se escribe en un campo de texto. El historial tiene
un límite razonable de entradas por página.

## 7. Limpieza no destructiva y máscaras

La imagen original **nunca se modifica**. El resultado limpio vive en la capa
de limpieza.

1. **Mask Brush** / **Mask Eraser** pintan trazos (punto o polilínea con radio)
   convertidos en máscaras `brush`; el borrador se guarda como máscara de tipo
   `erase` (o `erase=true`).
2. **Apply Cleaning** regenera la imagen limpia a partir del original, los globos
   y las máscaras. Si falla, se conserva la imagen limpia anterior y se muestra
   el error.
3. **Restore Original** oculta la limpieza (vuelve a verse el original) sin
   borrar las máscaras; **Apply Cleaning** puede reconstruirla después.
4. **Before / After** alterna entre la vista original y el resultado final.
5. Las máscaras `rect`, `polygon` y `brush` se persisten en `project.json` y se
   restauran al reabrir el proyecto. Los rectángulos OCR siguen usando el
   contrato clásico de inpainting.
6. Seguridad: se ignoran máscaras o rectángulos que superan el 60 % del área de
   la página.

## 8. Capas, visibilidad y filtros

Panel **Layers**:

- **Cleaning**: si está oculta, la vista previa y la exportación usan la imagen
  original en lugar de la limpia.
- **Text**: oculta todos los bloques de texto en preview/exportación.
- **Manual**: oculta solo los bloques manuales.

La capa original siempre está bloqueada. La capa `MANUAL` está activa por
defecto. Ocultar una capa afecta del mismo modo a la vista previa y al archivo
exportado.

Panel **Show**: filtra la lista de bloques por **All**, **Untranslated**,
**Translated**, **Edited**, **Manual** u **Overflow**.

## 9. Glosario, contexto e incidencias

- **Glossary**: abre un editor de pares término original → traducción preferida
  para el proyecto (una entrada por línea, `original=traduccion`). Las
  coincidencias exactas se aplican sin llamar al proveedor.
- Campo de **contexto** en la barra superior: texto breve de la página que se
  envía a proveedores contextuales (Ollama) para desambiguar.
- **Next Issue**: detecta y recorre bloques sin traducir (`UNTRANSLATED`) y
  textos que desbordan su caja (`OVERFLOW`), seleccionándolos en el lienzo.
- **Approve Page**: marca la página como aprobada.

Estados de página visibles en `ProcessingMetadata`: sin procesar, OCR
completado, traducción pendiente, traducida, limpieza pendiente, error, editada
manualmente, revisión pendiente y aprobada. Los bloques tienen estados propios
(`DETECTED`, `TRANSLATION_PENDING`, `TRANSLATED`, `MANUAL_EDITED`, `IGNORED`,
etc.).

## 10. Guardar, reanudar y exportar

- **Save** guarda el proyecto en la carpeta configurada (`~/.mangatl/projects`
  por defecto): imágenes originales y limpias PNG por página y `project.json`
  con esquema v2 (capas, bloques, estilos, regiones, máscaras, glosario,
  metadatos). El autoguardado y **Save** son atómicos para el JSON.
- **Back** vuelve al inicio; los proyectos recientes se listan en el workspace
  con **Resume** y **Delete**.
- Proyectos v1 antiguos se abren, se migran de forma determinista a v2 y se
  guarda una copia de seguridad (`project.json.v1.bak`) antes de reescribir.
  La imagen original no se altera. Si falta una imagen de página, se usa un
  marcador de posición con una nota recuperable en lugar de fallar por completo.
- **Export** guarda un archivo nuevo en el mismo formato que el original
  (imagen, PDF o CBZ) usando el renderer unificado a resolución original, sin
  capturas de JavaFX. El orden de páginas se conserva y el resultado coincide
  con la vista previa (incluidas capas y estilos).

## 11. Atajos y consejos

- `Ctrl+Z` / `Ctrl+Y` / `Ctrl+Shift+Z`: undo/redo por página.
- `Ctrl` + rueda: zoom; herramienta **Pan** para desplazar.
- Un clic fuera de un bloque deselecciona.
- Editar un bloque lo marca como editado manualmente (`MANUAL_EDITED`) y lo
  protege frente a reprocesamientos.
- Si no hay modelos instalados, abrir, editar, importar/exportar y la selección
  manual siguen disponibles; OCR/traducción mostrarán un error claro.
- No retraducir en lote una página ya traducida: **Translate All** omite
  páginas traducidas/aprobadas y **Retranslate** actúa solo sobre el bloque
  seleccionado.
