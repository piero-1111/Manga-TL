package com.mangatl.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Region;
import com.mangatl.testsupport.StubHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de FlaskClient contra un servidor HTTP local simulado.
 */
class FlaskClientTest {

    // Servidor stub que simula el microservidor Flask
    private StubHttpServer server;
    // Cliente apuntando al servidor stub
    private FlaskClient client;
    // Mapper para inspeccionar los cuerpos JSON enviados
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws Exception {
        // Levantamos el servidor stub en un puerto libre
        server = new StubHttpServer();
        client = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
    }

    @AfterEach
    void tearDown() {
        // Cerramos el servidor stub al terminar cada prueba
        server.close();
    }

    @Test
    void checkHealthReturnsTrueOn200() {
        // El stub responde 200 con {"status":"ok"}
        server.responseStatus = 200;
        server.responseBody = "{\"status\":\"ok\"}";
        assertTrue(client.checkHealth());
        assertEquals("/health", server.lastPath);
        assertEquals("GET", server.lastMethod);
    }

    @Test
    void checkHealthReturnsFalseOnError() {
        // Un codigo 500 indica que el servidor no esta sano
        server.responseStatus = 500;
        server.responseBody = "{\"error\":\"fallo\"}";
        assertFalse(client.checkHealth());
    }

    @Test
    void checkHealthReturnsFalseWhenServerIsDown() {
        // Apagamos el stub para simular servidor caido
        server.close();
        assertFalse(client.checkHealth());
    }

    @Test
    void performJapaneseOcrSendsImagePayload() throws Exception {
        // Preparamos una respuesta valida de OCR
        server.responseBody = "{\"bubbles\":[{\"id\":\"1\",\"text\":\"日本語\",\"x\":1,\"y\":2,\"width\":3,\"height\":4}]}";
        String result = client.performJapaneseOcr("QUJD");
        // Verificamos endpoint, cuerpo y respuesta
        assertEquals("/ocr/japanese", server.lastPath);
        assertEquals("POST", server.lastMethod);
        JsonNode body = mapper.readTree(server.lastBody);
        assertEquals("QUJD", body.get("image").asText());
        assertTrue(result.contains("日本語"));
    }

    @Test
    void performKoreanOcrSendsImagePayload() {
        // Verificamos el endpoint de OCR coreano
        server.responseBody = "{\"bubbles\":[]}";
        String result = client.performKoreanOcr("QUJD");
        assertEquals("/ocr/korean", server.lastPath);
        assertEquals("{\"bubbles\":[]}", result);
    }

    @Test
    void performInpaintBuildsBubblesArray() throws Exception {
        // Preparamos globos y verificamos el JSON enviado
        server.responseBody = "{\"image\":\"QUJD\"}";
        List<Bubble> bubbles = List.of(new Bubble("1", 5, 6, 7, 8, "texto", null, false));
        String result = client.performInpaint("QUJD", bubbles);
        assertEquals("/inpaint", server.lastPath);
        JsonNode body = mapper.readTree(server.lastBody);
        assertEquals("QUJD", body.get("image").asText());
        JsonNode sentBubbles = body.get("bubbles");
        assertTrue(sentBubbles.isArray());
        assertEquals(5, sentBubbles.get(0).get("x").asInt());
        assertEquals(6, sentBubbles.get(0).get("y").asInt());
        assertEquals(7, sentBubbles.get(0).get("width").asInt());
        assertEquals(8, sentBubbles.get(0).get("height").asInt());
        assertEquals("{\"image\":\"QUJD\"}", result);
    }

    @Test
    void performInpaintWithJsonStringEmbedsArray() throws Exception {
        // La variante con JSON en texto debe incrustar el arreglo correctamente
        server.responseBody = "{\"image\":\"QUJD\"}";
        String result = client.performInpaint("QUJD", "[{\"x\":1,\"y\":2,\"width\":3,\"height\":4}]");
        JsonNode body = mapper.readTree(server.lastBody);
        assertEquals(1, body.get("bubbles").get(0).get("x").asInt());
        assertEquals("{\"image\":\"QUJD\"}", result);
    }

    @Test
    void performInpaintWithInvalidJsonReturnsNull() {
        // Un arreglo JSON invalido no debe llegar al servidor
        server.responseBody = "{\"image\":\"QUJD\"}";
        assertNull(client.performInpaint("QUJD", "esto-no-es-json"));
        assertEquals("", server.lastPath);
    }

    @Test
    void postReturnsNullOnHttpError() {
        // Un 400/503 del servidor se traduce en null
        server.responseStatus = 400;
        server.responseBody = "{\"error\":\"imagen invalida\"}";
        assertNull(client.performJapaneseOcr("QUJD"));
    }

    @Test
    void postReturnsNullWhenServerIsDown() {
        // Apagamos el stub y verificamos que el cliente no lanza excepciones
        server.close();
        assertNull(client.performKoreanOcr("QUJD"));
    }

    @Test
    void baseUrlIsNormalizedWithoutTrailingSlash() {
        // El constructor debe quitar barras finales de la URL
        FlaskClient other = new FlaskClient(server.baseUrl() + "/", Duration.ofSeconds(1), Duration.ofSeconds(1));
        assertEquals(server.baseUrl(), other.getBaseUrl());
    }

    @Test
    void performInpaintWithMasksSendsRectPolygonAndBrushMasks() throws Exception {
        // Preparamos globos y mascaras de los tres tipos soportados
        server.responseBody = "{\"image\":\"QUJD\"}";
        List<Bubble> bubbles = List.of(new Bubble("1", 5, 6, 7, 8, "texto", null, false));
        CleaningMask rect = new CleaningMask("m1", new Region("r1", 1, 2, 3, 4), "manual");
        CleaningMask polygon = new CleaningMask("m2", new Region("r2", 0, 0, 10, 10), "manual");
        polygon.setType("polygon");
        polygon.getRegion().setPolygon(List.of(new double[]{2, 3}, new double[]{8, 3}, new double[]{5, 9}));
        CleaningMask brush = new CleaningMask("m3", new Region("r3", 0, 0, 1, 1), "manual");
        brush.setType("BRUSH");
        brush.getRegion().setPolygon(List.of(new double[]{4, 5}, new double[]{6, 7}));
        brush.putParameter("radius", "12.5");
        // Una mascara brush sin poligono cae al contrato rectangular
        CleaningMask brushWithoutPolygon = new CleaningMask("m4", new Region("r4", 9, 8, 7, 6), "manual");
        brushWithoutPolygon.setType("brush");

        String result = client.performInpaintWithMasks("QUJD", bubbles,
                List.of(rect, polygon, brush, brushWithoutPolygon));
        assertEquals("{\"image\":\"QUJD\"}", result);
        assertEquals("/inpaint", server.lastPath);
        JsonNode body = mapper.readTree(server.lastBody);
        assertEquals("QUJD", body.get("image").asText());
        assertEquals(1, body.get("bubbles").size());
        assertEquals(5, body.get("bubbles").get(0).get("x").asInt());
        JsonNode masks = body.get("masks");
        assertEquals(4, masks.size());
        assertEquals("rect", masks.get(0).get("type").asText());
        assertEquals(1, masks.get(0).get("x").asInt());
        assertEquals(2, masks.get(0).get("y").asInt());
        assertEquals(3, masks.get(0).get("width").asInt());
        assertEquals(4, masks.get(0).get("height").asInt());
        assertEquals("polygon", masks.get(1).get("type").asText());
        assertEquals(3, masks.get(1).get("points").size());
        assertEquals(2.0, masks.get(1).get("points").get(0).get(0).asDouble(), 1e-9);
        assertEquals(3.0, masks.get(1).get("points").get(0).get(1).asDouble(), 1e-9);
        assertEquals("brush", masks.get(2).get("type").asText());
        assertEquals(2, masks.get(2).get("points").size());
        assertEquals(12.5, masks.get(2).get("radius").asDouble(), 1e-9);
        assertEquals("rect", masks.get(3).get("type").asText());
        assertEquals(9, masks.get(3).get("x").asInt());
    }

    @Test
    void performInpaintWithMasksNormalizesBrushRadiusAndOmitsEmptyMasks() throws Exception {
        // Radio invalido, ausente o negativo se normaliza a valores seguros
        server.responseBody = "{\"image\":\"QUJD\"}";
        CleaningMask invalid = new CleaningMask("m1", new Region("r1", 0, 0, 1, 1), "manual");
        invalid.setType("brush");
        invalid.getRegion().setPolygon(List.of(new double[]{1, 1}, new double[]{2, 2}));
        invalid.putParameter("radius", "no-es-numero");
        CleaningMask negative = new CleaningMask("m2", new Region("r2", 0, 0, 1, 1), "manual");
        negative.setType("brush");
        negative.getRegion().setPolygon(List.of(new double[]{1, 1}));
        negative.putParameter("radius", "-4");
        CleaningMask missing = new CleaningMask("m3", new Region("r3", 0, 0, 1, 1), "manual");
        missing.setType("brush");
        missing.getRegion().setPolygon(List.of(new double[]{2, 2}));
        client.performInpaintWithMasks("QUJD", null, List.of(invalid, negative, missing));
        JsonNode masks = mapper.readTree(server.lastBody).get("masks");
        assertEquals(6.0, masks.get(0).get("radius").asDouble(), 1e-9);
        assertEquals(1.0, masks.get(1).get("radius").asDouble(), 1e-9);
        assertEquals(6.0, masks.get(2).get("radius").asDouble(), 1e-9);

        // Sin mascaras el campo masks no se envia y bubbles sigue presente
        client.performInpaintWithMasks("QUJD", List.of(), null);
        JsonNode body = mapper.readTree(server.lastBody);
        assertTrue(body.has("bubbles"));
        assertTrue(body.get("bubbles").isArray());
        assertEquals(0, body.get("bubbles").size());
        assertFalse(body.has("masks"));
        client.performInpaintWithMasks("QUJD", null, List.of());
        assertFalse(mapper.readTree(server.lastBody).has("masks"));
    }

    @Test
    void performInpaintWithMasksReturnsNullOnServerError() {
        // Un error HTTP del servidor se propaga como null sin lanzar excepciones
        server.responseStatus = 500;
        server.responseBody = "{\"error\":\"fallo\"}";
        CleaningMask rect = new CleaningMask("m1", new Region("r1", 1, 2, 3, 4), "manual");
        assertNull(client.performInpaintWithMasks("QUJD", List.of(), List.of(rect)));
    }
}
