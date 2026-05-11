package com.mangatl.providers.translation;

/**
 * TranslationProvider define el contrato que deben implementar los proveedores de traducción.
 * Se utiliza el patrón Strategy para poder cambiar entre distintos backends de traducción
 * (DeepL, Google, Ollama, etc.) sin acoplar la lógica de la aplicación a una implementación concreta.
 */
public interface TranslationProvider {

    /**
     * Traduce un texto desde un idioma origen a un idioma destino.
     * @param text el texto a traducir
     * @param sourceLanguage idioma origen (por ejemplo "ja" o "ko")
     * @param targetLanguage idioma destino (por ejemplo "es" o "en")
     * @return el texto traducido
     */
    String translate(String text, String sourceLanguage, String targetLanguage);
}

