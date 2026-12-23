package com.mangatl.workflow;

import com.mangatl.exceptions.TranslationException;
import com.mangatl.providers.translation.TranslationProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ContextualTranslationService traduce bloques individualmente o por lote
 * contextual manteniendo IDs estables. Si el proveedor no implementa la
 * interfaz contextual se usa el contrato individual con contexto/glosario
 * opcional. Las traducciones no se aplican al modelo hasta completar todo el
 * lote, de modo que un fallo conserva las traducciones anteriores.
 */
public final class ContextualTranslationService {

    /**
     * Constructor privado: servicio utilitario sin estado.
     */
    private ContextualTranslationService() {
        // No se instancia
    }

    /**
     * Traduce una lista de bloques y devuelve el mapa ID -> traduccion.
     * @param requests bloques a traducir
     * @param context contexto e idiomas
     * @param provider proveedor de traduccion activo
     * @return mapa ordenado ID -> traduccion
     * @throws TranslationException si no hay proveedor o falla el lote
     */
    public static Map<String, String> translate(List<TranslationRequest> requests,
                                                TranslationContext context,
                                                TranslationProvider provider) throws TranslationException {
        if (provider == null) {
            throw new TranslationException("no hay proveedor de traduccion configurado");
        }
        if (requests == null || requests.isEmpty()) {
            return new LinkedHashMap<>();
        }
        TranslationContext safeContext = context != null
                ? context : new TranslationContext("ja", "es", (Map<String, String>) null);
        Map<String, String> result = new LinkedHashMap<>();
        List<TranslationRequest> pending = new ArrayList<>();
        // Resolvemos directamente las entradas exactas del glosario sin llamar al proveedor
        for (TranslationRequest request : requests) {
            if (request == null || request.getId() == null) {
                continue;
            }
            String text = request.getText() == null ? "" : request.getText().trim();
            if (text.isEmpty()) {
                result.put(request.getId(), "");
                continue;
            }
            String glossaryMatch = safeContext.getGlossary().get(text);
            if (glossaryMatch != null && !glossaryMatch.isEmpty()) {
                result.put(request.getId(), glossaryMatch);
            } else {
                pending.add(request);
            }
        }
        if (pending.isEmpty()) {
            return result;
        }
        // Si el proveedor es contextual se usa una sola llamada con IDs estables
        if (provider instanceof ContextualTranslationProvider contextual) {
            Map<String, String> batch = contextual.translateBatch(pending, safeContext);
            if (batch == null) {
                throw new TranslationException("el proveedor contextual no devolvio traducciones");
            }
            for (TranslationRequest request : pending) {
                String translated = batch.get(request.getId());
                if (translated == null) {
                    throw new TranslationException("faltan traducciones para el bloque " + request.getId());
                }
                result.put(request.getId(), translated);
            }
            return result;
        }
        // Proveedor clasico: se llama bloque a bloque con la firma extendida
        for (TranslationRequest request : pending) {
            String translated = provider.translateWithContext(request.getText(),
                    safeContext.getSourceLanguage(), safeContext.getTargetLanguage(),
                    safeContext.getPageContext(), safeContext.getGlossary());
            if (translated == null) {
                throw new TranslationException("el proveedor devolvio una traduccion nula para "
                        + request.getId());
            }
            result.put(request.getId(), translated);
        }
        return result;
    }
}
