package com.mangatl.models;

/**
 * BlockState enumera las etapas visibles de un bloque de texto dentro del
 * flujo de scanlation. Se conserva como enum independiente del estado de
 * pagina para poder mostrar incidencias por bloque.
 */
public enum BlockState {
    // Bloque detectado por OCR sin traducir
    DETECTED,
    // OCR completado y texto original disponible
    OCR_COMPLETED,
    // Texto pendiente de traduccion
    TRANSLATION_PENDING,
    // Traduccion generada por un proveedor
    TRANSLATED,
    // Limpieza pendiente de aplicar
    CLEANING_PENDING,
    // Bloque editado manualmente (texto, estilo o geometria)
    MANUAL_EDITED,
    // Error de procesamiento en esta etapa
    ERROR,
    // Deteccion marcada como ignorada por el usuario
    IGNORED,
    // Bloque revisado y aprobado
    APPROVED
}
