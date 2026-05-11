package com.mangatl.providers.translation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * GoogleTranslateProvider es una implementación de TranslationProvider que actúa como stub para Google Translate.
 * Guarda una apiKey para futuras integraciones.
 */
public class GoogleTranslateProvider implements TranslationProvider {

    // Logger para registrar llamadas y mensajes de depuración.
    private static final Logger logger = LoggerFactory.getLogger(GoogleTranslateProvider.class);
    // Api key para autenticación con Google Translate (guardada para uso futuro).
    private final String apiKey;

    /**
     * Constructor que recibe la apiKey de Google Translate.
     * @param apiKey clave de API para Google Translate
     */
    public GoogleTranslateProvider(String apiKey) {
        // Guardamos la apiKey para futuras llamadas a la API.
        this.apiKey = apiKey;
    }

    /**
     * Traduce el texto usando Google Translate. Actualmente es un stub que devuelve el texto sin cambios.
     * @param text texto a traducir
     * @param sourceLanguage idioma origen (ej. "ja" o "ko")
     * @param targetLanguage idioma destino (ej. "es" o "en")
     * @return el texto original (implementación pendiente)
     */
    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage) {
        // Registramos que Google Translate todavía no está implementado.
        logger.info("Google Translate no implementado aún");
        // Devolvemos el texto original hasta implementar la integración real.
        return text;
    }
}

