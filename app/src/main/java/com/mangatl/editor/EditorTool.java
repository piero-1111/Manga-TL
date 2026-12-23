package com.mangatl.editor;

/**
 * EditorTool enumera las herramientas exclusivas del lienzo del editor.
 * Solo una herramienta puede estar activa a la vez para evitar conflictos
 * entre seleccion, texto, regiones, mascaras y desplazamiento.
 */
public enum EditorTool {
    // Seleccionar, mover y redimensionar bloques
    SELECT,
    // Crear un bloque de texto manual con un clic
    TEXT,
    // Crear una region manual rectangular
    REGION,
    // Pintar mascara de limpieza manual
    MASK_BRUSH,
    // Borrar trazos de la mascara manual
    MASK_ERASER,
    // Desplazar el lienzo sin modificar coordenadas del documento
    PAN
}
