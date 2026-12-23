package com.mangatl.services;

import com.mangatl.config.AppConfig;
import com.mangatl.providers.translation.AnthropicProvider;
import com.mangatl.providers.translation.DeepLProvider;
import com.mangatl.providers.translation.GeminiProvider;
import com.mangatl.providers.translation.GoogleTranslateProvider;
import com.mangatl.providers.translation.OllamaProvider;
import com.mangatl.providers.translation.TranslationProvider;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de la fabrica de proveedores de traduccion.
 */
class TranslationProviderFactoryTest {

    @Test
    void factoryCreatesConfiguredProvider() {
        // Ollama es el proveedor por defecto
        assertInstanceOf(OllamaProvider.class, TranslationProviderFactory.create(new AppConfig(new Properties())));

        // DeepL se crea cuando se configura translation.provider=deepl
        Properties deeplProps = new Properties();
        deeplProps.setProperty("translation.provider", "deepl");
        deeplProps.setProperty("deepl.api.key", "clave");
        TranslationProvider deepl = TranslationProviderFactory.create(new AppConfig(deeplProps));
        assertInstanceOf(DeepLProvider.class, deepl);
        assertTrue(deepl.requiresApiKey());

        // Google se crea cuando se configura translation.provider=google
        Properties googleProps = new Properties();
        googleProps.setProperty("translation.provider", "google");
        googleProps.setProperty("google.api.key", "clave");
        TranslationProvider google = TranslationProviderFactory.create(new AppConfig(googleProps));
        assertInstanceOf(GoogleTranslateProvider.class, google);
        assertTrue(google.requiresApiKey());

        // Claude se crea cuando se configura translation.provider=claude
        Properties claudeProps = new Properties();
        claudeProps.setProperty("translation.provider", "claude");
        claudeProps.setProperty("anthropic.api.key", "clave");
        TranslationProvider claude = TranslationProviderFactory.create(new AppConfig(claudeProps));
        assertInstanceOf(AnthropicProvider.class, claude);
        assertTrue(claude.requiresApiKey());

        // Gemini se crea cuando se configura translation.provider=gemini
        Properties geminiProps = new Properties();
        geminiProps.setProperty("translation.provider", "gemini");
        geminiProps.setProperty("gemini.api.key", "clave");
        TranslationProvider gemini = TranslationProviderFactory.create(new AppConfig(geminiProps));
        assertInstanceOf(GeminiProvider.class, gemini);
        assertTrue(gemini.requiresApiKey());
    }
}
