package com.mangatl.models;

/**
 * PageState enumera los estados basicos por los que pasa una pagina durante el
 * flujo de traduccion dentro de una sesion de procesamiento.
 * Los estados detallados de scanlation se guardan en ProcessingMetadata.state
 * para conservar compatibilidad con proyectos y pruebas existentes.
 */
public enum PageState {
    // Pagina cargada pero aun no procesada
    PENDING,
    // Pagina en proceso de OCR/inpainting/traduccion
    PROCESSING,
    // Pagina procesada y aprobada por el usuario
    APPROVED,
    // Pagina editada manualmente por el usuario
    EDITED,
    // Pagina omitida por el usuario
    SKIPPED
}
