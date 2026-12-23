package com.mangatl.providers.ocr;

import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;
import com.mangatl.services.FlaskClient;
import com.mangatl.testsupport.StubHttpServer;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de los OcrProvider (locales via Flask y remotos Google/Azure Vision)
 * y del parser de respuestas de OCR.
 */
class OcrProvidersTest {

    @Test
    void mangaOcrParsesBubblesFromFlask() throws Exception {
        // Stub que simula la respuesta de /ocr/japanese
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"bubbles\":["
                    + "{\"id\":\"b1\",\"text\":\"こんにちは\",\"x\":10,\"y\":20,\"width\":100,\"height\":50},"
                    + "{\"id\":\"b2\",\"text\":\"さようなら\",\"x\":5,\"y\":6,\"width\":7,\"height\":8}]}";
            FlaskClient client = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            MangaOcrProvider provider = new MangaOcrProvider(client);
            assertEquals("ja", provider.getSupportedLanguage());
            List<Bubble> bubbles = provider.detectBubbles("QUJD");
            assertEquals(2, bubbles.size());
            assertEquals("b1", bubbles.get(0).getId());
            assertEquals("こんにちは", bubbles.get(0).getOriginalText());
            assertEquals(10, bubbles.get(0).getX());
            assertEquals(20, bubbles.get(0).getY());
            assertEquals(100, bubbles.get(0).getWidth());
            assertEquals(50, bubbles.get(0).getHeight());
            assertEquals("/ocr/japanese", server.lastPath);
        }
    }

    @Test
    void paddleOcrParsesBubblesFromFlask() throws Exception {
        // Stub que simula la respuesta de /ocr/korean
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"bubbles\":[{\"id\":\"k1\",\"text\":\"안녕하세요\",\"x\":1,\"y\":2,\"width\":3,\"height\":4}]}";
            FlaskClient client = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            PaddleOcrProvider provider = new PaddleOcrProvider(client);
            assertEquals("ko", provider.getSupportedLanguage());
            List<Bubble> bubbles = provider.detectBubbles("QUJD");
            assertEquals(1, bubbles.size());
            assertEquals("안녕하세요", bubbles.get(0).getOriginalText());
            assertEquals("/ocr/korean", server.lastPath);
        }
    }

    @Test
    void localOcrProvidersThrowWhenFlaskFailsOrClientMissing() throws Exception {
        // Sin FlaskClient configurado se lanza OcrException
        assertThrows(OcrException.class, () -> new MangaOcrProvider(null).detectBubbles("QUJD"));
        assertThrows(OcrException.class, () -> new PaddleOcrProvider(null).detectBubbles("QUJD"));
        // Si Flask responde 503 el cliente devuelve null y el provider lanza OcrException
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 503;
            server.responseBody = "{\"error\":\"motor no disponible\"}";
            FlaskClient client = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(2));
            assertThrows(OcrException.class, () -> new MangaOcrProvider(client).detectBubbles("QUJD"));
        }
    }

    @Test
    void responseParserHandlesValidAndInvalidPayloads() throws Exception {
        // Respuesta valida con campos faltantes usa valores por defecto
        List<Bubble> bubbles = OcrResponseParser.parse("{\"bubbles\":[{\"text\":\"solo texto\"}]}");
        assertEquals(1, bubbles.size());
        assertEquals("solo texto", bubbles.get(0).getOriginalText());
        assertEquals(0, bubbles.get(0).getX());
        // Respuesta vacia de globos es valida
        assertTrue(OcrResponseParser.parse("{\"bubbles\":[]}").isEmpty());
        // Respuestas invalidas lanzan OcrException
        assertThrows(OcrException.class, () -> OcrResponseParser.parse(null));
        assertThrows(OcrException.class, () -> OcrResponseParser.parse("{\"otra\":[]}"));
        assertThrows(OcrException.class, () -> OcrResponseParser.parse("esto no es json"));
    }

    @Test
    void googleVisionParsesFullTextAnnotation() throws Exception {
        // Stub que simula Google Cloud Vision
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"responses\":[{\"fullTextAnnotation\":{\"pages\":[{\"blocks\":[{\"paragraphs\":[{"
                    + "\"words\":[{\"symbols\":[{\"text\":\"こ\"},{\"text\":\"ん\"}]},{\"symbols\":[{\"text\":\"に\"},{\"text\":\"ち\"},{\"text\":\"は\"}]}],"
                    + "\"boundingBox\":{\"vertices\":[{\"x\":10,\"y\":20},{\"x\":110,\"y\":20},{\"x\":110,\"y\":70},{\"x\":10,\"y\":70}]}"
                    + "}]}]}]}}]}";
            GoogleVisionProvider provider = new GoogleVisionProvider("clave", server.baseUrl() + "/annotate", "ja");
            assertEquals("ja", provider.getSupportedLanguage());
            List<Bubble> bubbles = provider.detectBubbles("QUJD");
            assertEquals(1, bubbles.size());
            assertEquals("こんにちは", bubbles.get(0).getOriginalText());
            assertEquals(10, bubbles.get(0).getX());
            assertEquals(20, bubbles.get(0).getY());
            assertEquals(100, bubbles.get(0).getWidth());
            assertEquals(50, bubbles.get(0).getHeight());
            assertTrue(server.lastPath.startsWith("/annotate?key=clave"));
            assertTrue(server.lastBody.contains("TEXT_DETECTION"));
            assertTrue(server.lastBody.contains("\"languageHints\":[\"ja\"]"));
        }
    }

    @Test
    void googleVisionFallsBackToTextAnnotationsAndValidatesConfig() throws Exception {
        // Stub con textAnnotations (formato alternativo)
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"responses\":[{\"textAnnotations\":["
                    + "{\"description\":\"texto completo\"},"
                    + "{\"description\":\"primera linea\",\"boundingPoly\":{\"vertices\":[{\"x\":1,\"y\":2},{\"x\":21,\"y\":2},{\"x\":21,\"y\":12},{\"x\":1,\"y\":12}]}}"
                    + "]}]}";
            GoogleVisionProvider provider = new GoogleVisionProvider("k", server.baseUrl(), "ko");
            List<Bubble> bubbles = provider.detectBubbles("QUJD");
            assertEquals(1, bubbles.size());
            assertEquals("primera linea", bubbles.get(0).getOriginalText());
            assertEquals(1, bubbles.get(0).getX());
            assertEquals(20, bubbles.get(0).getWidth());
            assertEquals(10, bubbles.get(0).getHeight());
        }
        // Sin API key se lanza OcrException antes de llamar a la red
        GoogleVisionProvider noKey = new GoogleVisionProvider("", "http://127.0.0.1:1/nada", "ja");
        assertThrows(OcrException.class, () -> noKey.detectBubbles("QUJD"));
        // Un error HTTP se propaga como OcrException
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 400;
            server.responseBody = "{\"error\":{\"message\":\"bad request\"}}";
            GoogleVisionProvider provider = new GoogleVisionProvider("k", server.baseUrl(), "ja");
            assertThrows(OcrException.class, () -> provider.detectBubbles("QUJD"));
        }
    }

    @Test
    void azureVisionParsesReadResult() throws Exception {
        // Stub que simula Azure AI Vision Image Analysis 4.0
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"readResult\":{\"blocks\":[{\"lines\":[{"
                    + "\"text\":\"안녕하세요\","
                    + "\"boundingPolygon\":[{\"x\":5,\"y\":6},{\"x\":55,\"y\":6},{\"x\":55,\"y\":26},{\"x\":5,\"y\":26}]"
                    + "}]}]}}";
            AzureVisionProvider provider = new AzureVisionProvider("clave-azure", server.baseUrl(), "ko");
            assertEquals("ko", provider.getSupportedLanguage());
            List<Bubble> bubbles = provider.detectBubbles("QUJD");
            assertEquals(1, bubbles.size());
            assertEquals("안녕하세요", bubbles.get(0).getOriginalText());
            assertEquals(5, bubbles.get(0).getX());
            assertEquals(6, bubbles.get(0).getY());
            assertEquals(50, bubbles.get(0).getWidth());
            assertEquals(20, bubbles.get(0).getHeight());
            assertTrue(server.lastPath.contains("/computervision/imageanalysis:analyze"));
            assertTrue(server.lastPath.contains("features=read"));
            assertTrue(server.lastPath.contains("language=ko"));
            assertEquals("clave-azure", server.lastHeaders.get("ocp-apim-subscription-key"));
        }
    }

    @Test
    void azureVisionValidatesConfigAndResponses() throws Exception {
        // Faltan key o endpoint
        assertThrows(OcrException.class, () -> new AzureVisionProvider("", "http://127.0.0.1:1", "ja").detectBubbles("QUJD"));
        assertThrows(OcrException.class, () -> new AzureVisionProvider("k", "", "ja").detectBubbles("QUJD"));
        // Base64 invalido
        AzureVisionProvider provider = new AzureVisionProvider("k", "http://127.0.0.1:1", "ja");
        assertThrows(OcrException.class, () -> provider.detectBubbles("@@no-base64@@"));
        // Respuesta sin readResult
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"algo\":\"distinto\"}";
            AzureVisionProvider bad = new AzureVisionProvider("k", server.baseUrl(), "ja");
            assertThrows(OcrException.class, () -> bad.detectBubbles("QUJD"));
            // Error HTTP
            server.responseStatus = 401;
            server.responseBody = "{\"error\":{\"message\":\"unauthorized\"}}";
            assertThrows(OcrException.class, () -> bad.detectBubbles("QUJD"));
        }
    }
}
