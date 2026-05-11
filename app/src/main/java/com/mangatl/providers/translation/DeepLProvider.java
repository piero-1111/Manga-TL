package com.mangatl.providers.translation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DeepLProvider es una implementación de TranslationProvider que actúa como stub para DeepL.
 * Guarda una apiKey para futuras integraciones.
 */
public class DeepLProvider implements TranslationProvider {

    // Logger para registrar llamadas y mensajes de depuración.
    private static final Logger logger = LoggerFactory.getLogger(DeepLProvider.class);
    // Api key para autenticación con DeepL (guardada para uso futuro).
    private final String apiKey;

    /**
     * Constructor que recibe la apiKey de DeepL.
     * @param apiKey clave de API para DeepL
     */
    public DeepLProvider(String apiKey) {
        // Guardamos la apiKey para futuras llamadas a la API.
        this.apiKey = apiKey;
    }

    /**
     * Traduce el texto usando DeepL. Actualmente es un stub que devuelve el texto sin cambios.
     * @param text texto a traducir
     * @param sourceLanguage idioma origen (ej. "ja" o "ko")
     * @param targetLanguage idioma destino (ej. "es" o "en")
     * @return el texto original (implementación pendiente)
     */
    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage) {
        // Registramos que DeepL todavía no está implementado.
        logger.info("DeepL no implementado aún");
        // Devolvemos el texto original hasta implementar la integración real.
        return text;
    }
}

