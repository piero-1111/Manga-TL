package com.mangatl.providers.translation;

import com.mangatl.exceptions.TranslationException;
import com.mangatl.testsupport.StubHttpServer;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de los TranslationProvider reales (Ollama, DeepL y Google Translate)
 * contra un servidor HTTP local simulado.
 */
class TranslationProvidersTest {

    @Test
    void ollamaTranslatesAgainstLocalEndpoint() throws Exception {
        // Levantamos un stub que responde como /api/generate de Ollama
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"response\":\"Hola mundo\"}";
            OllamaProvider provider = new OllamaProvider(server.baseUrl(), "qwen2.5:7b", Duration.ofSeconds(5));
            String result = provider.translate("こんにちは世界", "ja", "es");
            assertEquals("Hola mundo", result);
            assertEquals("/api/generate", server.lastPath);
            // El cuerpo debe incluir modelo, prompt, stream=false y think=false
            assertTrue(server.lastBody.contains("\"model\":\"qwen2.5:7b\""));
            assertTrue(server.lastBody.contains("\"stream\":false"));
            assertTrue(server.lastBody.contains("\"think\":false"));
            assertTrue(server.lastBody.contains("Japanese"));
            assertTrue(server.lastBody.contains("Spanish"));
            assertFalse(provider.requiresApiKey());
        }
    }

    @Test
    void ollamaReturnsInputForBlankTextWithoutCallingHttp() throws Exception {
        // Un texto vacio no debe generar peticion HTTP
        try (StubHttpServer server = new StubHttpServer()) {
            OllamaProvider provider = new OllamaProvider(server.baseUrl(), "modelo", Duration.ofSeconds(5));
            assertEquals("", provider.translate("", "ja", "es"));
            assertEquals("   ", provider.translate("   ", "ko", "en"));
            assertEquals(null, provider.translate(null, "ja", "es"));
            assertEquals("", server.lastPath);
        }
    }

    @Test
    void ollamaThrowsOnHttpErrorAndEmptyResponse() throws Exception {
        // HTTP 500 se reporta como TranslationException
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 500;
            server.responseBody = "{\"error\":\"modelo no encontrado\"}";
            OllamaProvider provider = new OllamaProvider(server.baseUrl(), "modelo", Duration.ofSeconds(5));
            TranslationException error = assertThrows(TranslationException.class,
                    () -> provider.translate("texto", "ja", "es"));
            assertTrue(error.getMessage().contains("500"));
            // Una respuesta sin campo response tambien debe fallar
            server.responseStatus = 200;
            server.responseBody = "{}";
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
        }
    }

    @Test
    void ollamaThrowsWhenServerIsDown() throws Exception {
        // Puerto cerrado: debe propagarse como TranslationException
        StubHttpServer server = new StubHttpServer();
        String baseUrl = server.baseUrl();
        server.close();
        OllamaProvider provider = new OllamaProvider(baseUrl, "modelo", Duration.ofSeconds(2));
        assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
    }

    @Test
    void deepLTranslatesAndSendsExpectedForm() throws Exception {
        // Stub que responde con el formato de DeepL
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"translations\":[{\"detected_source_language\":\"JA\",\"text\":\"Hola\"}]}";
            DeepLProvider provider = new DeepLProvider("clave-secreta", server.baseUrl() + "/v2/translate", Duration.ofSeconds(5));
            String result = provider.translate("こんにちは", "ja", "es");
            assertEquals("Hola", result);
            assertEquals("/v2/translate", server.lastPath);
            assertTrue(server.lastBody.contains("auth_key=clave-secreta"));
            assertTrue(server.lastBody.contains("source_lang=JA"));
            assertTrue(server.lastBody.contains("target_lang=ES"));
            assertTrue(provider.requiresApiKey());
        }
    }

    @Test
    void deepLRequiresApiKeyAndHandlesErrors() throws Exception {
        // Sin API key no debe llamar a la red
        DeepLProvider noKey = new DeepLProvider("", "http://127.0.0.1:1/nada", Duration.ofSeconds(2));
        TranslationException missing = assertThrows(TranslationException.class,
                () -> noKey.translate("texto", "ja", "es"));
        assertTrue(missing.getMessage().contains("API key"));
        // Con key y HTTP 456 (cuota) se propaga el error
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 456;
            server.responseBody = "{\"message\":\"Quota exceeded\"}";
            DeepLProvider provider = new DeepLProvider("k", server.baseUrl(), Duration.ofSeconds(5));
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
            // Respuesta sin translations tambien falla
            server.responseStatus = 200;
            server.responseBody = "{\"translations\":[]}";
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
        }
    }

    @Test
    void googleTranslateTranslatesAndUnescapesHtml() throws Exception {
        // Stub que responde con el formato de Google Cloud Translation v2
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"data\":{\"translations\":[{\"translatedText\":\"Hola &amp; adi&#39;s\"}]}}";
            GoogleTranslateProvider provider = new GoogleTranslateProvider("mi-key", server.baseUrl() + "/language/translate/v2", Duration.ofSeconds(5));
            String result = provider.translate("こんにちは", "ja", "es");
            assertEquals("Hola & adi's", result);
            assertTrue(server.lastPath.startsWith("/language/translate/v2?key=mi-key"));
            assertTrue(server.lastBody.contains("\"source\":\"ja\""));
            assertTrue(server.lastBody.contains("\"target\":\"es\""));
            assertTrue(server.lastBody.contains("\"format\":\"text\""));
            assertTrue(provider.requiresApiKey());
        }
    }

    @Test
    void googleTranslateRequiresApiKeyAndHandlesErrors() throws Exception {
        // Sin API key no debe llamar a la red
        GoogleTranslateProvider noKey = new GoogleTranslateProvider("", "http://127.0.0.1:1/nada", Duration.ofSeconds(2));
        assertThrows(TranslationException.class, () -> noKey.translate("texto", "ja", "es"));
        // Con key y error HTTP se propaga la excepcion
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 403;
            server.responseBody = "{\"error\":{\"message\":\"API key not valid\"}}";
            GoogleTranslateProvider provider = new GoogleTranslateProvider("k", server.baseUrl(), Duration.ofSeconds(5));
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
            // Respuesta sin traducciones tambien falla
            server.responseStatus = 200;
            server.responseBody = "{\"data\":{\"translations\":[]}}";
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
        }
    }

    @Test
    void anthropicTranslatesAndSendsExpectedHeadersAndBody() throws Exception {
        // Stub que responde con el formato de mensajes de Anthropic
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"content\":[{\"type\":\"text\",\"text\":\"Hola mundo\"}]}";
            AnthropicProvider provider = new AnthropicProvider("clave-claude", server.baseUrl() + "/v1/messages",
                    "claude-3-5-haiku-latest", Duration.ofSeconds(5));
            String result = provider.translate("こんにちは", "ja", "es");
            assertEquals("Hola mundo", result);
            assertEquals("/v1/messages", server.lastPath);
            assertEquals("clave-claude", server.lastHeaders.get("x-api-key"));
            assertEquals("2023-06-01", server.lastHeaders.get("anthropic-version"));
            assertTrue(server.lastBody.contains("\"model\":\"claude-3-5-haiku-latest\""));
            assertTrue(server.lastBody.contains("\"role\":\"user\""));
            assertTrue(server.lastBody.contains("Japanese"));
            assertTrue(server.lastBody.contains("Spanish"));
            assertTrue(provider.requiresApiKey());
        }
    }

    @Test
    void anthropicRequiresApiKeyAndHandlesErrors() throws Exception {
        // Sin API key no debe llamar a la red
        AnthropicProvider noKey = new AnthropicProvider("", "http://127.0.0.1:1/nada", "modelo", Duration.ofSeconds(2));
        TranslationException missing = assertThrows(TranslationException.class,
                () -> noKey.translate("texto", "ja", "es"));
        assertTrue(missing.getMessage().contains("API key"));
        // Con key y error HTTP se propaga la excepcion
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 401;
            server.responseBody = "{\"error\":{\"message\":\"invalid x-api-key\"}}";
            AnthropicProvider provider = new AnthropicProvider("k", server.baseUrl(), "modelo", Duration.ofSeconds(5));
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
            // Respuesta sin bloques de texto tambien falla
            server.responseStatus = 200;
            server.responseBody = "{\"content\":[]}";
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
        }
    }

    @Test
    void geminiTranslatesAndSendsExpectedRequest() throws Exception {
        // Stub que responde con el formato de Gemini generateContent
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hola mundo\"}]}}]}";
            GeminiProvider provider = new GeminiProvider("clave-gemini", server.baseUrl(),
                    "gemini-2.0-flash", Duration.ofSeconds(5));
            String result = provider.translate("こんにちは", "ja", "es");
            assertEquals("Hola mundo", result);
            assertTrue(server.lastPath.startsWith("/gemini-2.0-flash:generateContent?key=clave-gemini"));
            assertTrue(server.lastBody.contains("\"contents\""));
            assertTrue(server.lastBody.contains("Japanese"));
            assertTrue(server.lastBody.contains("Spanish"));
            assertTrue(server.lastBody.contains("\"maxOutputTokens\":1024"));
            assertTrue(provider.requiresApiKey());
        }
    }

    @Test
    void geminiRequiresApiKeyAndHandlesErrors() throws Exception {
        // Sin API key no debe llamar a la red
        GeminiProvider noKey = new GeminiProvider("", "http://127.0.0.1:1/nada", "modelo", Duration.ofSeconds(2));
        TranslationException missing = assertThrows(TranslationException.class,
                () -> noKey.translate("texto", "ja", "es"));
        assertTrue(missing.getMessage().contains("API key"));
        // Con key y error HTTP se propaga la excepcion
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 400;
            server.responseBody = "{\"error\":{\"message\":\"API key not valid\"}}";
            GeminiProvider provider = new GeminiProvider("k", server.baseUrl(), "modelo", Duration.ofSeconds(5));
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
            // Respuesta sin candidatos tambien falla
            server.responseStatus = 200;
            server.responseBody = "{\"candidates\":[]}";
            assertThrows(TranslationException.class, () -> provider.translate("texto", "ja", "es"));
        }
    }

    @Test
    void languageSupportMapsCodesAndNames() {
        // Verificamos la conversion de codigos para prompts y DeepL
        assertEquals("Japanese", LanguageSupport.englishName("JA"));
        assertEquals("Korean", LanguageSupport.englishName("ko"));
        assertEquals("Spanish", LanguageSupport.englishName("es"));
        assertEquals("English", LanguageSupport.englishName("en"));
        assertEquals("desconocido", LanguageSupport.englishName("desconocido"));
        assertEquals("JA", LanguageSupport.deepLCode(" ja "));
        assertEquals("KO", LanguageSupport.deepLCode("ko"));
        assertEquals("", LanguageSupport.normalize(null));
    }
}
