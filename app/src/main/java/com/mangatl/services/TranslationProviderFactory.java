package com.mangatl.services;

import com.mangatl.config.AppConfig;
import com.mangatl.providers.translation.AnthropicProvider;
import com.mangatl.providers.translation.DeepLProvider;
import com.mangatl.providers.translation.GeminiProvider;
import com.mangatl.providers.translation.GoogleTranslateProvider;
import com.mangatl.providers.translation.OllamaProvider;
import com.mangatl.providers.translation.TranslationProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * TranslationProviderFactory construye el TranslationProvider activo segun la
 * configuracion del usuario (Ollama local, DeepL o Google Cloud Translation).
 * Se usa tanto al iniciar la aplicacion como al guardar cambios en Ajustes.
 */
public final class TranslationProviderFactory {

    // Logger para registrar el proveedor seleccionado
    private static final Logger logger = LoggerFactory.getLogger(TranslationProviderFactory.class);

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private TranslationProviderFactory() {
        // No se instancia
    }

    /**
     * Crea el proveedor de traduccion configurado.
     * @param config configuracion de la aplicacion
     * @return proveedor listo para usar
     */
    public static TranslationProvider create(AppConfig config) {
        // Leemos el nombre del proveedor configurado
        String providerName = config.getTranslationProviderName();
        switch (providerName) {
            case "deepl":
                logger.info("Usando DeepL como proveedor de traduccion");
                return new DeepLProvider(config);
            case "google":
                logger.info("Usando Google Translate como proveedor de traduccion");
                return new GoogleTranslateProvider(config);
            case "claude":
                logger.info("Usando Anthropic Claude como proveedor de traduccion");
                return new AnthropicProvider(config);
            case "gemini":
                logger.info("Usando Google Gemini como proveedor de traduccion");
                return new GeminiProvider(config);
            case "ollama":
            default:
                logger.info("Usando Ollama local ({}) como proveedor de traduccion", config.getOllamaModel());
                return new OllamaProvider(config);
        }
    }
}
