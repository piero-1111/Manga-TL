package com.mangatl.config;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de AppConfig y ServerConfig: valores por defecto, overrides y utilidades.
 */
class AppConfigTest {

    @Test
    void defaultsAreSafeForLocalDevelopment() {
        // Configuracion vacia: deben aplicarse los valores por defecto
        AppConfig config = new AppConfig(new Properties());
        assertEquals("127.0.0.1", config.getFlaskHost());
        assertEquals(5000, config.getFlaskPort());
        assertEquals("http://127.0.0.1:5000", config.getFlaskBaseUrl());
        assertEquals("http://127.0.0.1:11434", config.getOllamaUrl());
        assertEquals("ollama", config.getTranslationProviderName());
        assertEquals("es", config.getDefaultTargetLanguage());
        assertEquals("password123", config.getDemoPassword());
        assertEquals("123456", config.getVerificationCode());
        // Los servicios en la nube no traen credenciales por defecto
        assertEquals("", config.getAnthropicApiKey());
        assertEquals("", config.getGeminiApiKey());
        assertFalse(config.getAnthropicUrl().isEmpty());
        assertFalse(config.getGeminiUrl().isEmpty());
        assertFalse(config.getAnthropicModel().isEmpty());
        assertFalse(config.getGeminiModel().isEmpty());
        assertTrue(config.getHttpTimeoutSeconds() > 0);
        assertTrue(config.getFlaskStartupTimeoutSeconds() > 0);
    }

    @Test
    void propertiesOverrideDefaults() {
        // Sobreescribimos varios valores con properties
        Properties props = new Properties();
        props.setProperty("flask.port", "5055");
        props.setProperty("ollama.model", "llama3.1");
        props.setProperty("translation.provider", "DEEPL");
        props.setProperty("ollama.url", "http://127.0.0.1:9999/");
        AppConfig config = new AppConfig(props);
        // Verificamos que se respeten los valores configurados
        assertEquals(5055, config.getFlaskPort());
        assertEquals("http://127.0.0.1:5055", config.getFlaskBaseUrl());
        assertEquals("llama3.1", config.getOllamaModel());
        assertEquals("deepl", config.getTranslationProviderName());
        // La URL de Ollama se normaliza sin barra final
        assertEquals("http://127.0.0.1:9999", config.getOllamaUrl());
    }

    @Test
    void invalidIntegerFallsBackToDefault() {
        // Un puerto no numerico no debe romper la carga
        Properties props = new Properties();
        props.setProperty("flask.port", "no-es-numero");
        AppConfig config = new AppConfig(props);
        assertEquals(5000, config.getFlaskPort());
    }

    @Test
    void envNameConversion() {
        // Verificamos la conversion de claves a nombres de variable de entorno
        assertEquals("MANGATL_FLASK_PORT", AppConfig.toEnvName("flask.port"));
        assertEquals("MANGATL_DEEPL_API_KEY", AppConfig.toEnvName("deepl.api-key"));
    }

    @Test
    void stripTrailingSlashRemovesAllTrailingSlashes() {
        // Probamos varios casos de barras finales
        assertEquals("http://host:5000", AppConfig.stripTrailingSlash("http://host:5000///"));
        assertEquals("http://host:5000", AppConfig.stripTrailingSlash("http://host:5000"));
    }

    @Test
    void projectRootIsDetectedAndContainsFlaskScript() {
        // Buscamos la raiz del proyecto desde el directorio de pruebas (app/)
        Optional<java.nio.file.Path> root = AppConfig.findProjectRoot();
        assertTrue(root.isPresent(), "Debe detectarse la raiz del proyecto");
        assertTrue(java.nio.file.Files.isRegularFile(root.get().resolve("flask").resolve("app.py")));
        // La configuracion debe resolver el script y un comando python
        AppConfig config = new AppConfig(new Properties());
        assertNotNull(config.getFlaskScriptPath());
        assertNotNull(config.getFlaskPythonCommand());
    }

    @Test
    void setUpdatesAndClearsValuesInMemory() {
        // set sobreescribe valores y vacio elimina la propiedad para volver al default
        AppConfig config = new AppConfig(new Properties());
        config.set("ollama.model", "gemma2:2b");
        assertEquals("gemma2:2b", config.getOllamaModel());
        config.set("ollama.model", "");
        assertEquals("qwen2.5:7b", config.getOllamaModel());
        // Una clave vacia es un error de uso
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> config.set(" ", "valor"));
    }

    @Test
    void saveAndLoadRoundTripPersistsSettings() throws Exception {
        // Guardamos una configuracion en un archivo temporal y la recargamos
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("mangatl-config");
        java.nio.file.Path file = dir.resolve("config.properties");
        try {
            AppConfig config = new AppConfig(new Properties());
            config.set("translation.provider", "deepl");
            config.set("deepl.api.key", "clave-prueba");
            config.set("anthropic.api.key", "clave-claude");
            config.set("gemini.api.key", "clave-gemini");
            config.set("ollama.model", "mistral:7b");
            config.set("auth.password.hash", "pbkdf2_sha256$1$c2Fs$aGFzaA==");
            config.save(file);
            assertTrue(java.nio.file.Files.isRegularFile(file));
            AppConfig loaded = AppConfig.loadFrom(file);
            assertEquals("deepl", loaded.getTranslationProviderName());
            assertEquals("clave-prueba", loaded.getDeepLApiKey());
            assertEquals("clave-claude", loaded.getAnthropicApiKey());
            assertEquals("clave-gemini", loaded.getGeminiApiKey());
            assertEquals("mistral:7b", loaded.getOllamaModel());
            assertTrue(loaded.hasCustomPassword());
        } finally {
            java.nio.file.Files.deleteIfExists(file);
            java.nio.file.Files.deleteIfExists(dir);
        }
    }

    @Test
    void httpUrlValidationAcceptsOnlyHttpAndHttps() {
        // Solo URLs http/https con host son validas
        assertTrue(AppConfig.isValidHttpUrl("http://127.0.0.1:11434"));
        assertTrue(AppConfig.isValidHttpUrl("https://api.deepl.com/v2/translate"));
        assertFalse(AppConfig.isValidHttpUrl("http://"));
        assertFalse(AppConfig.isValidHttpUrl("file:///etc/passwd"));
        assertFalse(AppConfig.isValidHttpUrl("ftp://example.com"));
        assertFalse(AppConfig.isValidHttpUrl("not-a-url"));
        assertFalse(AppConfig.isValidHttpUrl(null));
        assertFalse(AppConfig.isValidHttpUrl("   "));
    }

    @Test
    void serverConfigBuildsEndpointUrls() {
        // La URL base debe terminar sin barra y el endpoint debe tener una sola barra
        String base = ServerConfig.getBaseUrl();
        assertFalse(base.endsWith("/"));
        assertEquals(base + "/auth/login", ServerConfig.endpoint(ServerConfig.AUTH_LOGIN));
    }
}
