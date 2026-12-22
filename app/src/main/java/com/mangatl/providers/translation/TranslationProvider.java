package com.mangatl.providers.translation;

import com.mangatl.exceptions.TranslationException;

/**
 * TranslationProvider define el contrato que deben implementar los proveedores de traduccion.
 * Se utiliza el patron Strategy para poder cambiar entre distintos backends de traduccion
 * (Ollama, DeepL, Google, etc.) sin acoplar la logica de la aplicacion a una implementacion concreta.
 */
public interface TranslationProvider {

    /**
     * Traduce un texto desde un idioma origen a un idioma destino.
     * @param text el texto a traducir
     * @param sourceLanguage idioma origen (por ejemplo "ja" o "ko")
     * @param targetLanguage idioma destino (por ejemplo "es" o "en")
     * @return el texto traducido
     * @throws TranslationException si el proveedor falla o no esta configurado
     */
    String translate(String text, String sourceLanguage, String targetLanguage) throws TranslationException;

    /**
     * Indica si el proveedor necesita una API key para funcionar.
     * @return true si requiere credenciales (DeepL, Google), false si es local (Ollama)
     */
    boolean requiresApiKey();
}
