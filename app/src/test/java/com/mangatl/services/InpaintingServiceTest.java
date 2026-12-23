package com.mangatl.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mangatl.exceptions.InpaintingException;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Region;
import com.mangatl.testsupport.StubHttpServer;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de InpaintingService: respaldo local Java2D y ruta remota via Flask.
 */
class InpaintingServiceTest {

    /**
     * Crea una imagen azul de prueba.
     * @param width ancho
     * @param height alto
     * @return imagen RGB azul
     */
    private BufferedImage blueImage(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    @Test
    void localInpaintingPaintsBubbleWhiteAndPreservesOutside() throws Exception {
        // Sin Flask habilitado se usa el respaldo local Java2D
        InpaintingService service = new InpaintingService(null, false, true);
        BufferedImage original = blueImage(40, 40);
        Bubble bubble = new Bubble("1", 10, 10, 20, 20, "texto", null, false);
        BufferedImage cleaned = service.eraseText(original, List.of(bubble));
        // El centro del globo queda blanco
        Color center = new Color(cleaned.getRGB(20, 20));
        assertEquals(255, center.getRed());
        assertEquals(255, center.getGreen());
        assertEquals(255, center.getBlue());
        // Una esquina lejos del globo conserva el azul original
        Color corner = new Color(cleaned.getRGB(0, 0));
        assertEquals(0, corner.getRed());
        assertEquals(0, corner.getGreen());
        assertEquals(255, corner.getBlue());
        // La imagen original no se modifica
        assertEquals(Color.BLUE.getRGB(), original.getRGB(20, 20));
        assertNotEquals(original, cleaned);
    }

    @Test
    void noBubblesReturnsSameImage() throws Exception {
        // Sin globos el servicio devuelve la misma imagen sin cambios
        InpaintingService service = new InpaintingService(null, false, true);
        BufferedImage original = blueImage(10, 10);
        assertSame(original, service.eraseText(original, List.of()));
        assertSame(original, service.eraseText(original, null));
    }

    @Test
    void nullImageThrowsInpaintingException() {
        // Una imagen nula debe reportarse con InpaintingException
        InpaintingService service = new InpaintingService(null, false, true);
        assertThrows(InpaintingException.class, () -> service.eraseText(null, List.of()));
    }

    @Test
    void withoutFlaskOrFallbackThrowsInpaintingException() {
        // Si no hay ningun metodo habilitado se debe propagar el error
        InpaintingService service = new InpaintingService(null, false, false);
        BufferedImage original = blueImage(10, 10);
        assertThrows(InpaintingException.class, () -> service.eraseText(original,
                List.of(new Bubble("1", 1, 1, 5, 5, "x", null, false))));
    }

    @Test
    void remoteInpaintingIsUsedWhenFlaskResponds() throws Exception {
        // Preparamos una imagen verde que simula la respuesta de Flask
        BufferedImage remote = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = remote.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 20, 20);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(remote, "png", out);
        String remoteBase64 = Base64.getEncoder().encodeToString(out.toByteArray());

        // Levantamos el stub del microservidor Flask
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"image\":\"" + remoteBase64 + "\"}";
            FlaskClient flaskClient = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            InpaintingService service = new InpaintingService(flaskClient, true, true);
            BufferedImage original = blueImage(20, 20);
            Bubble bubble = new Bubble("1", 2, 2, 8, 8, "texto", null, false);
            BufferedImage cleaned = service.eraseText(original, List.of(bubble));
            // Debe devolverse la imagen del servidor (verde) y haberse llamado a /inpaint
            assertEquals("/inpaint", server.lastPath);
            Color center = new Color(cleaned.getRGB(10, 10));
            assertEquals(255, center.getGreen());
            assertEquals(0, center.getBlue());
        }
    }

    @Test
    void fallsBackToLocalWhenFlaskFails() throws Exception {
        // El stub responde 503; el servicio debe caer al respaldo local
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 503;
            server.responseBody = "{\"error\":\"no disponible\"}";
            FlaskClient flaskClient = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            InpaintingService service = new InpaintingService(flaskClient, true, true);
            BufferedImage cleaned = service.eraseText(blueImage(30, 30),
                    List.of(new Bubble("1", 5, 5, 10, 10, "texto", null, false)));
            // El respaldo local pinta de blanco el centro del globo
            Color center = new Color(cleaned.getRGB(10, 10));
            assertNotNull(center);
            assertEquals(255, center.getRed());
            assertTrue(cleaned.getWidth() == 30);
        }
    }

    @Test
    void invalidRemoteResponseFallsBackToLocal() throws Exception {
        // Respuesta sin campo image -> respaldo local
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"algo\":\"distinto\"}";
            FlaskClient flaskClient = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            InpaintingService service = new InpaintingService(flaskClient, true, true);
            BufferedImage cleaned = service.eraseText(blueImage(30, 30),
                    List.of(new Bubble("1", 5, 5, 10, 10, "texto", null, false)));
            assertEquals(255, new Color(cleaned.getRGB(10, 10)).getRed());
        }
    }

    @Test
    void localMasksRectPolygonAndBrushPaintOnlySelectedAreas() throws Exception {
        // Preparamos una pagina azul y tres mascaras manuales mas una ignorada
        InpaintingService service = new InpaintingService(null, false, true);
        BufferedImage original = blueImage(100, 100);

        CleaningMask rect = new CleaningMask("m1", new Region("r1", 10, 10, 20, 20), "manual");
        CleaningMask polygon = new CleaningMask("m2", new Region("r2", 0, 0, 1, 1), "manual");
        polygon.setType("polygon");
        polygon.getRegion().setPolygon(List.of(new double[]{60, 10}, new double[]{90, 10}, new double[]{75, 40}));
        CleaningMask brush = new CleaningMask("m3", new Region("r3", 0, 0, 1, 1), "manual");
        brush.setType("brush");
        brush.getRegion().setPolygon(List.of(new double[]{10, 70}, new double[]{40, 70}));
        brush.putParameter("radius", "5");
        CleaningMask ignored = new CleaningMask("m4", new Region("r4", 50, 50, 20, 20), "manual");
        ignored.setState("IGNORED");

        BufferedImage cleaned = service.eraseMasks(original, List.of(rect, polygon, brush, ignored));
        assertNotNull(cleaned);
        assertTrue(cleaned.getWidth() == 100 && cleaned.getHeight() == 100);
        // Rectangulo: centro blanco y exterior azul
        assertEquals(Color.WHITE.getRGB(), cleaned.getRGB(20, 20));
        assertEquals(Color.BLUE.getRGB(), cleaned.getRGB(5, 5));
        // Poligono: interior blanco, fuera del triangulo azul
        assertEquals(Color.WHITE.getRGB(), cleaned.getRGB(75, 20));
        assertEquals(Color.BLUE.getRGB(), cleaned.getRGB(62, 35));
        // Pincel: el trazo con radio cubre el punto medio
        assertEquals(Color.WHITE.getRGB(), cleaned.getRGB(25, 70));
        assertEquals(Color.BLUE.getRGB(), cleaned.getRGB(25, 85));
        // Mascara IGNORED no se aplica
        assertEquals(Color.BLUE.getRGB(), cleaned.getRGB(60, 60));
        // El original permanece intacto en todas las zonas
        assertEquals(Color.BLUE.getRGB(), original.getRGB(20, 20));
        assertEquals(Color.BLUE.getRGB(), original.getRGB(75, 20));
        assertEquals(Color.BLUE.getRGB(), original.getRGB(25, 70));
        // Sin mascaras devuelve la misma instancia y una imagen nula falla
        assertSame(original, service.eraseMasks(original, List.of()));
        assertSame(original, service.eraseWithMasks(original, null, null));
        assertThrows(InpaintingException.class, () -> service.eraseMasks(null, List.of(rect)));
    }

    @Test
    void localMaskAndBubbleInpaintingRespectSixtyPercentSafetyFilter() throws Exception {
        // Regiones que cubren mas del 60% de la pagina se ignoran por seguridad
        InpaintingService service = new InpaintingService(null, false, true);
        BufferedImage original = blueImage(100, 100);
        Bubble hugeBubble = new Bubble("1", 0, 0, 95, 95, "texto", null, false);
        BufferedImage afterHugeBubble = service.eraseText(original, List.of(hugeBubble));
        assertEquals(Color.BLUE.getRGB(), afterHugeBubble.getRGB(50, 50));

        CleaningMask hugeRect = new CleaningMask("m1", new Region("r1", 0, 0, 90, 90), "manual");
        CleaningMask hugePolygon = new CleaningMask("m2", new Region("r2", 0, 0, 1, 1), "manual");
        hugePolygon.setType("polygon");
        hugePolygon.getRegion().setPolygon(List.of(new double[]{0, 0}, new double[]{95, 0},
                new double[]{95, 95}, new double[]{0, 95}));
        CleaningMask hugeBrush = new CleaningMask("m3", new Region("r3", 0, 0, 1, 1), "manual");
        hugeBrush.setType("brush");
        hugeBrush.getRegion().setPolygon(List.of(new double[]{0, 50}, new double[]{95, 50}));
        hugeBrush.putParameter("radius", "40");
        BufferedImage afterHugeMasks = service.eraseMasks(original,
                List.of(hugeRect, hugePolygon, hugeBrush));
        assertEquals(Color.BLUE.getRGB(), afterHugeMasks.getRGB(20, 20));
        assertEquals(Color.BLUE.getRGB(), afterHugeMasks.getRGB(50, 50));
        assertEquals(Color.BLUE.getRGB(), afterHugeMasks.getRGB(90, 20));

        // Una region pequena si se limpia
        CleaningMask smallRect = new CleaningMask("m4", new Region("r4", 10, 10, 20, 20), "manual");
        BufferedImage afterSmall = service.eraseMasks(original, List.of(smallRect));
        assertEquals(Color.WHITE.getRGB(), afterSmall.getRGB(20, 20));
        assertEquals(Color.BLUE.getRGB(), afterSmall.getRGB(80, 80));
    }

    @Test
    void remoteMaskInpaintingSendsMasksAndReturnsServerImage() throws Exception {
        // El servidor responde una imagen verde; verificamos el contrato de mascaras
        BufferedImage remote = blueImage(20, 20);
        Graphics2D g = remote.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 20, 20);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(remote, "png", out);
        String remoteBase64 = Base64.getEncoder().encodeToString(out.toByteArray());

        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"image\":\"" + remoteBase64 + "\"}";
            FlaskClient flaskClient = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            InpaintingService service = new InpaintingService(flaskClient, true, true);
            BufferedImage original = blueImage(20, 20);
            CleaningMask rect = new CleaningMask("m1", new Region("r1", 2, 2, 8, 8), "manual");
            BufferedImage cleaned = service.eraseMasks(original, List.of(rect));
            assertEquals("/inpaint", server.lastPath);
            JsonNode body = new ObjectMapper().readTree(server.lastBody);
            assertEquals(0, body.get("bubbles").size());
            assertEquals(1, body.get("masks").size());
            assertEquals("rect", body.get("masks").get(0).get("type").asText());
            assertEquals(2, body.get("masks").get(0).get("x").asInt());
            assertEquals(8, body.get("masks").get(0).get("width").asInt());
            assertEquals(255, new Color(cleaned.getRGB(10, 10)).getGreen());
            assertEquals(0, new Color(cleaned.getRGB(10, 10)).getBlue());
            assertEquals(Color.BLUE.getRGB(), original.getRGB(10, 10));
        }
    }

    @Test
    void remoteMaskFailureFallsBackToLocalAndNoMethodThrows() throws Exception {
        // Con Flask caido y respaldo local habilitado se limpia localmente
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 503;
            server.responseBody = "{\"error\":\"no disponible\"}";
            FlaskClient flaskClient = new FlaskClient(server.baseUrl(), Duration.ofSeconds(2), Duration.ofSeconds(5));
            InpaintingService service = new InpaintingService(flaskClient, true, true);
            BufferedImage cleaned = service.eraseWithMasks(blueImage(30, 30), List.of(),
                    List.of(new CleaningMask("m1", new Region("r1", 5, 5, 10, 10), "manual")));
            // El pixel limpiado queda blanco (255,255,255) y el exterior conserva el azul
            assertEquals(255, new Color(cleaned.getRGB(10, 10)).getRed());
            assertEquals(255, new Color(cleaned.getRGB(10, 10)).getGreen());
            assertEquals(0, new Color(cleaned.getRGB(0, 0)).getRed());
        }
        // Sin Flask ni respaldo local se lanza InpaintingException
        InpaintingService unavailable = new InpaintingService(null, false, false);
        assertThrows(InpaintingException.class, () -> unavailable.eraseMasks(blueImage(10, 10),
                List.of(new CleaningMask("m1", new Region("r1", 1, 1, 5, 5), "manual"))));
    }
}
