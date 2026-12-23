package com.mangatl.providers.translation;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * LocalModelCatalog reune los modelos gratuitos recomendados para traducir
 * en local con Ollama. Todos son modelos abiertos que no requieren API key
 * ni conexion a internet una vez descargados.
 */
public final class LocalModelCatalog {

    // Modelo por defecto recomendado para traducir manga
    public static final String DEFAULT_MODEL_ID = "qwen2.5:7b";

    // Lista ordenada de recomendaciones (primero la opcion recomendada)
    private static final List<LocalModelInfo> RECOMMENDED = Collections.unmodifiableList(Arrays.asList(
            new LocalModelInfo("qwen2.5:7b", "Qwen 2.5 7B", "~4.7 GB",
                    "Best balance of translation quality and speed for manga and manhwa dialogue.", true),
            new LocalModelInfo("qwen2.5:3b", "Qwen 2.5 3B", "~1.9 GB",
                    "Lightweight and fast; a good choice for laptops with 8 GB of RAM.", false),
            new LocalModelInfo("llama3.1:8b", "Llama 3.1 8B", "~4.7 GB",
                    "Strong general-purpose model with reliable Spanish and English output.", false),
            new LocalModelInfo("gemma2:9b", "Gemma 2 9B", "~5.5 GB",
                    "Natural sounding translations; needs a GPU or 16 GB of RAM for good speed.", false),
            new LocalModelInfo("mistral:7b", "Mistral 7B", "~4.1 GB",
                    "Well rounded open model maintained by a large community.", false),
            new LocalModelInfo("gemma2:2b", "Gemma 2 2B", "~1.6 GB",
                    "Very small model for low-memory machines; faster but less precise.", false)));

    /**
     * Constructor privado: clase utilitaria con constantes y metodos estaticos.
     */
    private LocalModelCatalog() {
        // No se instancia
    }

    /**
     * Devuelve la lista de modelos gratuitos recomendados.
     * @return lista inmutable de modelos recomendados
     */
    public static List<LocalModelInfo> recommended() {
        // La lista ya es inmutable para evitar modificaciones externas
        return RECOMMENDED;
    }

    /**
     * Busca un modelo recomendado por su identificador.
     * @param modelId identificador de Ollama
     * @return informacion del modelo o null si no esta en el catalogo
     */
    public static LocalModelInfo find(String modelId) {
        if (modelId == null) {
            return null;
        }
        for (LocalModelInfo info : RECOMMENDED) {
            if (info.getId().equals(modelId)) {
                return info;
            }
        }
        return null;
    }
}
