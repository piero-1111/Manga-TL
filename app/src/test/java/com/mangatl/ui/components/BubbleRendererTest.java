package com.mangatl.ui.components;

import com.mangatl.models.Bubble;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Pruebas de BubbleRenderer: composicion de traducciones sobre la imagen limpia.
 */
class BubbleRendererTest {

    /**
     * Crea una imagen roja solida para detectar donde se dibuja el globo.
     * @param width ancho en pixeles
     * @param height alto en pixeles
     * @return imagen de prueba
     */
    private BufferedImage solidImage(int width, int height) {
        // Rellenamos todos los pixeles de rojo puro para comparar despues
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, Color.RED.getRGB());
            }
        }
        return image;
    }

    @Test
    void renderReturnsSameImageWhenThereAreNoTranslations() {
        // Sin globos traducidos la imagen base se devuelve sin copiar
        BufferedImage base = solidImage(24, 24);
        assertSame(base, BubbleRenderer.render(base, Collections.emptyList()));
        Bubble withoutTranslation = new Bubble("1", 2, 2, 10, 10, "日本語", null, false);
        assertSame(base, BubbleRenderer.render(base, List.of(withoutTranslation)));
        assertSame(base, BubbleRenderer.render(base, null));
    }

    @Test
    void renderReturnsNullForNullBase() {
        // Sin imagen base no hay nada que componer
        assertNull(BubbleRenderer.render(null, Collections.emptyList()));
    }

    @Test
    void renderDrawsBubbleAndTextOverTheBaseWithoutMutatingIt() {
        // Con una traduccion valida se crea una nueva imagen con el globo visible
        BufferedImage base = solidImage(120, 80);
        Bubble bubble = new Bubble("1", 10, 10, 80, 40, "こんにちは", "Hola", false);
        BufferedImage result = BubbleRenderer.render(base, List.of(bubble));

        // La imagen original no debe ser modificada: se devuelve una copia
        assertNotSame(base, result);
        assertEquals(Color.RED.getRGB(), base.getRGB(50, 30));
        assertEquals(120, result.getWidth());
        assertEquals(80, result.getHeight());

        // Un punto interior del globo alejado del texto queda blanco y el fondo exterior sigue rojo
        Color inside = new Color(result.getRGB(15, 15));
        org.junit.jupiter.api.Assertions.assertTrue(inside.getRed() > 180 && inside.getGreen() > 180
                && inside.getBlue() > 180, "El interior del globo debe ser claro");
        assertEquals(Color.RED.getRGB(), result.getRGB(2, 2));

        // La traduccion debe estar dibujada en oscuro (no texto blanco sobre fondo blanco)
        int darkPixels = 0;
        for (int y = 10; y < 50; y++) {
            for (int x = 10; x < 90; x++) {
                Color pixel = new Color(result.getRGB(x, y));
                if (pixel.getRed() < 80 && pixel.getGreen() < 80 && pixel.getBlue() < 80) {
                    darkPixels++;
                }
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(darkPixels > 0,
                "El texto traducido debe quedar visible en negro sobre el globo");
    }

    @Test
    void wrappingPrefersSmallerFontInsteadOfSplittingWords() throws Exception {
        // Preparamos metricas reales de fuente para probar el ajuste de palabras
        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        try {
            java.awt.Font bigFont = new java.awt.Font("Dialog", java.awt.Font.BOLD, 20);
            g.setFont(bigFont);
            java.awt.FontMetrics bigMetrics = g.getFontMetrics();
            java.lang.reflect.Method wrap = BubbleRenderer.class.getDeclaredMethod(
                    "wrapText", String.class, java.awt.FontMetrics.class, int.class, boolean.class);
            wrap.setAccessible(true);
            // Un ancho apenas menor que la palabra obliga a rechazar ese tamano sin partirla
            int width = bigMetrics.stringWidth("derribaremos") - 1;
            assertNull(wrap.invoke(null, "derribaremos", bigMetrics, width, false));
            // Al permitir particion solo como ultimo recurso debe dividir la palabra
            @SuppressWarnings("unchecked")
            List<String> split = (List<String>) wrap.invoke(null, "derribaremos", bigMetrics, width, true);
            org.junit.jupiter.api.Assertions.assertTrue(split.size() > 1);
            // Con una fuente menor la palabra completa cabe en una sola linea
            g.setFont(new java.awt.Font("Dialog", java.awt.Font.BOLD, 10));
            java.awt.FontMetrics smallMetrics = g.getFontMetrics();
            Object fitted = wrap.invoke(null, "derribaremos", smallMetrics, width, false);
            org.junit.jupiter.api.Assertions.assertEquals(List.of("derribaremos"), fitted);
        } finally {
            g.dispose();
        }
    }

    @Test
    void renderSkipsBubblesOutsideTheImageBounds() {
        // Un globo completamente fuera de la imagen no debe lanzar errores
        BufferedImage base = solidImage(30, 30);
        Bubble outside = new Bubble("1", 100, 100, 20, 20, "x", "fuera", false);
        BufferedImage result = BubbleRenderer.render(base, List.of(outside));
        assertNotSame(base, result);
        assertEquals(Color.RED.getRGB(), result.getRGB(5, 5));
    }
}
