package com.mangatl.providers.translation;

import com.mangatl.exceptions.TranslationException;

import java.util.Collections;
import java.util.Map;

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

    /**
     * Variante opcional con contexto y glosario. Por defecto delega en translate()
     * para mantener compatibles los proveedores existentes.
     * @param text texto original
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param context contexto limitado de pagina (puede ser vacio)
     * @param glossary glosario del proyecto (puede ser vacio)
     * @return traduccion
     * @throws TranslationException si el proveedor falla
     */
    default String translateWithContext(String text, String sourceLanguage, String targetLanguage,
                                        String context, Map<String, String> glossary)
            throws TranslationException {
        return translate(text, sourceLanguage, targetLanguage);
    }

    /**
     * Devuelve un glosario vacio seguro para proveedores que no lo usen.
     * @return mapa inmutable vacio
     */
    default Map<String, String> emptyGlossary() {
        return Collections.emptyMap();
    }
}
