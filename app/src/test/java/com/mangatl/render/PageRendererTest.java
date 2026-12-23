package com.mangatl.render;

import com.mangatl.models.Bubble;
import com.mangatl.models.Layer;
import com.mangatl.models.Page;
import com.mangatl.models.TextStyle;
import com.mangatl.services.ExportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas del renderer unificado: resolucion original, capas, estilos,
 * rotacion, ajuste de texto, inmutabilidad de imagenes y exportacion coherente.
 */
class PageRendererTest {

    private BufferedImage solid(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(color);
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        return image;
    }

    private Bubble bubble(String id, int x, int y, int w, int h, String translated) {
        Bubble bubble = new Bubble(id, x, y, w, h, "origen", translated, false);
        return bubble;
    }

    private boolean containsDarkPixel(BufferedImage image, int x0, int y0, int x1, int y1) {
        for (int y = Math.max(0, y0); y < Math.min(image.getHeight(), y1); y++) {
            for (int x = Math.max(0, x0); x < Math.min(image.getWidth(), x1); x++) {
                Color color = new Color(image.getRGB(x, y));
                if (color.getRed() < 80 && color.getGreen() < 80 && color.getBlue() < 80) {
                    return true;
                }
            }
        }
        return false;
    }

    private int diffPixels(BufferedImage a, BufferedImage b) {
        int diff = 0;
        for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y++) {
            for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    diff++;
                }
            }
        }
        return diff;
    }

    @Test
    void renderPageKeepsOriginalResolutionAndDoesNotMutateInputs() {
        BufferedImage original = solid(120, 160, Color.RED);
        BufferedImage cleaned = solid(120, 160, Color.BLUE);
        Bubble bubble = bubble("1", 10, 10, 100, 60, "Hola mundo");
        Page page = new Page(0, original, cleaned, List.of(bubble));

        BufferedImage output = PageRenderer.renderPage(page);
        assertNotNull(output);
        assertEquals(120, output.getWidth());
        assertEquals(160, output.getHeight());
        assertNotSame(original, output);
        assertNotSame(cleaned, output);
        // Original y limpia permanecen intactas
        assertEquals(Color.RED.getRGB(), original.getRGB(0, 0));
        assertEquals(Color.BLUE.getRGB(), cleaned.getRGB(0, 0));
        // Esquina fuera del bloque conserva la imagen limpia
        assertEquals(Color.BLUE.getRGB(), output.getRGB(0, 0));
        // Dentro del bloque hay fondo claro y texto oscuro
        Color inside = new Color(output.getRGB(15, 15));
        assertTrue(inside.getRed() > 200 && inside.getGreen() > 200 && inside.getBlue() > 200);
        assertTrue(containsDarkPixel(output, 10, 10, 110, 70));
        // El documento de la pagina no se altera
        assertEquals(1, page.getBubbles().size());
        assertEquals(Color.RED.getRGB(), page.getOriginalImage().getRGB(119, 159));
    }

    @Test
    void layersControlBaseAndVisibility() {
        BufferedImage original = solid(80, 80, Color.RED);
        BufferedImage cleaned = solid(80, 80, Color.GREEN);
        Bubble bubble = bubble("1", 10, 10, 60, 30, "Visible");
        Page page = new Page(0, original, cleaned, List.of(bubble));

        // Ocultar limpieza usa la imagen original como base
        page.getDocument().findLayer(Layer.Type.CLEANING).setVisible(false);
        BufferedImage beforeCleaning = PageRenderer.renderPage(page);
        assertEquals(Color.RED.getRGB(), beforeCleaning.getRGB(0, 0));
        page.getDocument().findLayer(Layer.Type.CLEANING).setVisible(true);

        // Ocultar texto devuelve exactamente la base (sin dibujar bloques)
        page.getDocument().findLayer(Layer.Type.TEXT).setVisible(false);
        assertSame(cleaned, PageRenderer.renderPage(page));
        page.getDocument().findLayer(Layer.Type.TEXT).setVisible(true);

        // Un bloque manual respeta la capa MANUAL
        page.getBubbles().get(0).setManual(true);
        page.getDocument().findLayer(Layer.Type.MANUAL).setVisible(false);
        assertSame(cleaned, PageRenderer.renderPage(page));
        page.getDocument().findLayer(Layer.Type.MANUAL).setVisible(true);
        BufferedImage manualVisible = PageRenderer.renderPage(page);
        assertNotSame(cleaned, manualVisible);
        assertTrue(containsDarkPixel(manualVisible, 10, 10, 70, 40));
    }

    @Test
    void styleColorRotationAndAlignmentAffectRenderedOutput() {
        BufferedImage original = solid(120, 100, Color.WHITE);
        BufferedImage cleaned = solid(120, 100, Color.WHITE);
        Bubble bubble = bubble("1", 10, 10, 100, 70, "Hola mundo largo");
        bubble.getStyle().setFontSize(18);
        bubble.getStyle().setColor("#000000");
        Page page = new Page(0, original, cleaned, List.of(bubble));
        BufferedImage black = PageRenderer.renderPage(page);

        bubble.getStyle().setColor("#FF0000");
        BufferedImage red = PageRenderer.renderPage(page);
        assertNotEquals(0, diffPixels(black, red));

        bubble.getStyle().setColor("#000000");
        bubble.getStyle().setRotation(45.0);
        BufferedImage rotated = PageRenderer.renderPage(page);
        assertNotEquals(0, diffPixels(black, rotated));

        bubble.getStyle().setRotation(0.0);
        bubble.getStyle().setHorizontalAlignment("left");
        BufferedImage left = PageRenderer.renderPage(page);
        bubble.getStyle().setHorizontalAlignment("right");
        BufferedImage right = PageRenderer.renderPage(page);
        assertNotEquals(0, diffPixels(left, right));

        bubble.getStyle().setHorizontalAlignment("center");
        bubble.getStyle().setBold(false);
        bubble.getStyle().setItalic(true);
        BufferedImage italic = PageRenderer.renderPage(page);
        assertNotEquals(0, diffPixels(black, italic));
    }

    @Test
    void layoutTextFitsWithoutSplittingWordsWhenPossibleAndDetectsOverflow() {
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scratch.createGraphics();
        try {
            TextStyle explicit = new TextStyle();
            explicit.setFontSize(14);
            PageRenderer.TextLayout layout = PageRenderer.layoutText(g, "Hola", 200, 100, explicit);
            assertEquals(14, layout.font.getSize());
            assertFalse(layout.overflow);
            assertEquals(1, layout.lines.size());

            TextStyle auto = new TextStyle();
            PageRenderer.TextLayout autoLayout = PageRenderer.layoutText(g, "Hola", 200, 100, auto);
            assertTrue(autoLayout.font.getSize() <= PageRenderer.MAX_AUTO_FONT_SIZE);
            assertTrue(autoLayout.font.getSize() >= PageRenderer.MIN_FONT_SIZE);

            // Texto largo en caja muy baja debe marcar desbordamiento
            TextStyle big = new TextStyle();
            big.setFontSize(30);
            PageRenderer.TextLayout overflow = PageRenderer.layoutText(
                    g, "Una frase larga que ocupa muchas lineas y no cabe", 30, 18, big);
            assertTrue(overflow.overflow);

            // Sin partir palabras: una palabra mas ancha que la caja falla al ajustar
            g.setFont(new Font("Dialog", Font.PLAIN, 16));
            FontMetrics fm = g.getFontMetrics();
            assertNull(PageRenderer.wrapText("Supercalifragilisticoexpialidoso", fm, 20, false));
            List<String> split = PageRenderer.wrapText("Supercalifragilisticoexpialidoso", fm, 40, true);
            assertTrue(split.size() > 1);
            assertTrue(PageRenderer.ellipsize("Texto muy largo", fm, 20).endsWith("..."));
            assertTrue(PageRenderer.wrapText("", fm, 50, false).size() == 1);
        } finally {
            g.dispose();
        }
    }

    @Test
    void colorParsingAndFontFallbackAreSafe() {
        assertEquals(Color.RED, PageRenderer.parseColor("#FF0000"));
        assertEquals(Color.BLACK, PageRenderer.parseColor("no-es-color"));
        assertEquals(Color.BLACK, PageRenderer.parseColor(null));
        Color alpha = PageRenderer.parseColor("#00FF0080");
        assertEquals(255, alpha.getGreen());
        assertEquals(128, alpha.getAlpha());
        assertEquals("Dialog", PageRenderer.resolveFontFamily("FuenteInexistenteXYZ", "Hola"));
        assertEquals("Dialog", PageRenderer.resolveFontFamily(null, "Hola"));
        TextStyle style = new TextStyle();
        style.setBold(true);
        style.setItalic(true);
        style.setLetterSpacing(2.0);
        Font font = PageRenderer.buildFont(style, 18, "Hola");
        assertEquals(18, font.getSize());
        assertTrue(font.isBold());
        assertTrue(font.isItalic());
    }

    @Test
    void nullInputsAndEmptyLegacyRenderAreHandled() {
        assertNull(PageRenderer.renderPage(null));
        assertNull(PageRenderer.render(null, null, null));
        assertNull(PageRenderer.renderLegacy(null, null));
        BufferedImage base = solid(20, 20, Color.ORANGE);
        assertSame(base, PageRenderer.renderLegacy(base, List.of()));
        // Un globo sin traduccion no se dibuja y devuelve la misma base
        Bubble empty = bubble("1", 0, 0, 10, 10, "   ");
        assertSame(base, PageRenderer.renderLegacy(base, List.of(empty)));
        // Un bloque sin dimensiones tampoco se dibuja
        Bubble zero = bubble("2", 0, 0, 0, 0, "Hola");
        assertSame(base, PageRenderer.renderLegacy(base, List.of(zero)));
    }

    @Test
    void rendererOutputExportsToCbzAndPngWithOriginalResolution(@TempDir Path tempDir) throws Exception {
        BufferedImage first = PageRenderer.renderPage(
                new Page(0, solid(90, 130, Color.WHITE), solid(90, 130, Color.WHITE),
                        List.of(bubble("1", 10, 10, 70, 40, "Pagina uno"))));
        BufferedImage second = PageRenderer.renderPage(
                new Page(1, solid(110, 150, Color.WHITE), solid(110, 150, Color.WHITE),
                        List.of(bubble("2", 20, 20, 70, 50, "Pagina dos"))));
        ExportService exportService = new ExportService();
        File cbz = tempDir.resolve("salida.cbz").toFile();
        exportService.export(List.of(first, second), cbz);
        List<BufferedImage> reloaded = exportService.loadPages(cbz);
        assertEquals(2, reloaded.size());
        assertEquals(90, reloaded.get(0).getWidth());
        assertEquals(130, reloaded.get(0).getHeight());
        assertEquals(110, reloaded.get(1).getWidth());
        assertEquals(150, reloaded.get(1).getHeight());

        File png = tempDir.resolve("pagina.png").toFile();
        exportService.export(List.of(first), png);
        List<BufferedImage> reloadedPng = exportService.loadPages(png);
        assertEquals(1, reloadedPng.size());
        assertEquals(90, reloadedPng.get(0).getWidth());
        assertEquals(130, reloadedPng.get(0).getHeight());
    }
}
