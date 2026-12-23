package com.mangatl.workflow;

import com.mangatl.exceptions.TranslationException;

import java.util.List;
import java.util.Map;

/**
 * ContextualTranslationProvider es una interfaz opcional para proveedores que
 * pueden traducir varios bloques en una sola llamada recibiendo contexto y
 * glosario. Las respuestas se asocian por ID estable.
 */
public interface ContextualTranslationProvider {

    /**
     * Traduce un lote de bloques recibiendo contexto limitado y glosario.
     * @param requests bloques con ID estable y texto original
     * @param context contexto de pagina e idiomas
     * @return mapa ID -> traduccion; todos los IDs solicitados deben estar presentes
     * @throws TranslationException si el proveedor falla
     */
    Map<String, String> translateBatch(List<TranslationRequest> requests, TranslationContext context)
            throws TranslationException;
}
