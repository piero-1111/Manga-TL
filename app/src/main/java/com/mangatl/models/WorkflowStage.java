package com.mangatl.models;

/**
 * WorkflowStage enumera las etapas visibles del flujo de scanlation por pagina.
 * Se almacena en ProcessingMetadata.state para no romper el enum PageState
 * legado ni los proyectos existentes.
 */
public enum WorkflowStage {
    // Sin procesar
    UNPROCESSED,
    // OCR finalizado
    OCR_COMPLETED,
    // Traduccion pendiente
    TRANSLATION_PENDING,
    // Traduccion completada
    TRANSLATED,
    // Limpieza pendiente
    CLEANING_PENDING,
    // Procesamiento fallido
    ERROR,
    // Modificado manualmente
    MANUAL_EDITED,
    // Revision pendiente
    REVIEW_PENDING,
    // Aprobado
    APPROVED
}
