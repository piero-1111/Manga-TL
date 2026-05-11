package com.mangatl.providers.translation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OllamaProvider es una implementación de TranslationProvider que actúa como stub para Ollama.
 * Implementa el patrón Strategy permitiendo intercambiar proveedores de traducción.
 */
public class OllamaProvider implements TranslationProvider {

    // Logger para registrar llamadas y mensajes de depuración.
    private static final Logger logger = LoggerFactory.getLogger(OllamaProvider.class);

    /**
     * Constructor sin parámetros para OllamaProvider.
     */
    public OllamaProvider() {
        // Constructor vacío; no hay configuración inicial por ahora.
    }

    /**
     * Traduce el texto usando Ollama. Actualmente es un stub que devuelve el texto sin cambios.
     * @param text texto a traducir
     * @param sourceLanguage idioma origen (ej. "ja" o "ko")
     * @param targetLanguage idioma destino (ej. "es" o "en")
     * @return el texto original (implementación pendiente)
     */
    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage) {
        // Registramos que Ollama todavía no está implementado.
        logger.info("Ollama no implementado aún");
        // Devolvemos el texto original hasta implementar la integración real.
        return text;
    }
}

