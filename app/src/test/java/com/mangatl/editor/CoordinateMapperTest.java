package com.mangatl.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pruebas del CoordinateMapper: relacion de aspecto, letterboxing, zoom, pan,
 * conversion ida/vuelta y limitacion de rectangulos dentro de la imagen.
 */
class CoordinateMapperTest {

    private static final double EPS = 1e-6;

    @Test
    void fitModePreservesAspectRatioAndCentersLetterbox() {
        // Imagen 200x100 en viewport cuadrado 100x100: escala 0.5 y bandas verticales de 25px
        CoordinateMapper mapper = new CoordinateMapper(200, 100, 100, 100);
        assertEquals(0.5, mapper.getScale(), EPS);
        assertEquals(0.0, mapper.getOffsetX(), EPS);
        assertEquals(25.0, mapper.getOffsetY(), EPS);
        assertArrayEquals(new double[]{0.0, 25.0}, mapper.imageToScreen(0, 0), EPS);
        assertArrayEquals(new double[]{100.0, 75.0}, mapper.imageToScreen(200, 100), EPS);
        // Ida y vuelta sin perdida
        double[] screen = mapper.imageToScreen(37.5, 62.25);
        double[] back = mapper.screenToImage(screen[0], screen[1]);
        assertEquals(37.5, back[0], EPS);
        assertEquals(62.25, back[1], EPS);
    }

    @Test
    void viewportChangesRecalculateScaleAndOffsets() {
        // Viewport mas ancho que alto: bandas horizontales
        CoordinateMapper mapper = new CoordinateMapper(100, 100, 300, 150);
        assertEquals(1.5, mapper.getScale(), EPS);
        assertEquals(75.0, mapper.getOffsetX(), EPS);
        assertEquals(0.0, mapper.getOffsetY(), EPS);
        CoordinateMapper resized = mapper.withViewport(50, 50);
        assertEquals(0.5, resized.getScale(), EPS);
        assertEquals(0.0, resized.getOffsetX(), EPS);
        assertEquals(0.0, resized.getOffsetY(), EPS);
        // La imagen original no cambia al cambiar viewport
        assertEquals(100, resized.getImageWidth());
        assertEquals(100, resized.getImageHeight());
    }

    @Test
    void zoomIsClampedAndScalesAroundViewportCenter() {
        // Zoom minimo y maximo limitados
        CoordinateMapper base = new CoordinateMapper(100, 100, 100, 100);
        assertEquals(0.1, base.withZoom(0.001).getZoom(), EPS);
        assertEquals(16.0, base.withZoom(999).getZoom(), EPS);
        // Zoom 2 con pan: doble escala y desplazamiento aplicado
        CoordinateMapper zoomed = base.withZoom(2.0).withPan(10, -5);
        assertEquals(2.0, zoomed.getScale(), EPS);
        assertEquals(-40.0, zoomed.getOffsetX(), EPS);
        assertEquals(-55.0, zoomed.getOffsetY(), EPS);
        double[] image = zoomed.screenToImage(zoomed.imageToScreen(25, 75)[0],
                zoomed.imageToScreen(25, 75)[1]);
        assertEquals(25.0, image[0], EPS);
        assertEquals(75.0, image[1], EPS);
    }

    @Test
    void panShiftsImageOnScreenWithoutChangingImageCoordinates() {
        CoordinateMapper mapper = new CoordinateMapper(100, 200, 100, 100, 1.0, 15.0, 30.0);
        // Fit scale 0.5: ancho 50, alto 100; offset base x=25 y=0
        assertEquals(0.5, mapper.getScale(), EPS);
        assertEquals(40.0, mapper.getOffsetX(), EPS);
        assertEquals(30.0, mapper.getOffsetY(), EPS);
        double[] screen = mapper.imageToScreen(10, 20);
        assertArrayEquals(new double[]{45.0, 40.0}, screen, EPS);
    }

    @Test
    void clampToImageLimitsToBounds() {
        CoordinateMapper mapper = new CoordinateMapper(500, 400, 100, 100);
        assertArrayEquals(new double[]{0.0, 0.0}, mapper.clampToImage(-30, -10), EPS);
        assertArrayEquals(new double[]{500.0, 400.0}, mapper.clampToImage(999, 999), EPS);
        assertArrayEquals(new double[]{12.0, 34.0}, mapper.clampToImage(12, 34), EPS);
    }

    @Test
    void clampImageRectRespectsMinimumSizeAndBounds() {
        // Un rectangulo que sale por la derecha se recorta y mantiene el minimo
        CoordinateMapper mapper = new CoordinateMapper(200, 150, 200, 150);
        double[] rect = mapper.clampImageRect(180, 140, 100, 100, 20, 16);
        assertEquals(180.0, rect[0], EPS);
        assertEquals(134.0, rect[1], EPS);
        assertEquals(20.0, rect[2], EPS);
        assertEquals(16.0, rect[3], EPS);
        // Dimensiones menores que el minimo se elevan
        double[] small = mapper.clampImageRect(-50, -50, 2, 3, 24, 18);
        assertEquals(0.0, small[0], EPS);
        assertEquals(0.0, small[1], EPS);
        assertEquals(24.0, small[2], EPS);
        assertEquals(18.0, small[3], EPS);
        // Rectangulo mayor que toda la imagen queda del tamano de la imagen
        double[] huge = mapper.clampImageRect(10, 20, 9999, 9999, 10, 10);
        assertEquals(0.0, huge[0], EPS);
        assertEquals(0.0, huge[1], EPS);
        assertEquals(200.0, huge[2], EPS);
        assertEquals(150.0, huge[3], EPS);
    }

    @Test
    void screenRectToImageNormalizesReverseDragAndClamps() {
        // Viewport igual a imagen, escala 1 y sin offsets
        CoordinateMapper mapper = new CoordinateMapper(100, 100, 100, 100);
        // Arrastre de abajo-derecha hacia arriba-izquierda
        double[] rect = mapper.screenRectToImage(70, 80, 20, 30);
        assertEquals(20.0, rect[0], EPS);
        assertEquals(30.0, rect[1], EPS);
        assertEquals(50.0, rect[2], EPS);
        assertEquals(50.0, rect[3], EPS);
        // Arrastre que sale de la imagen se limita
        double[] clipped = mapper.screenRectToImage(-20, -10, 150, 200);
        assertEquals(0.0, clipped[0], EPS);
        assertEquals(0.0, clipped[1], EPS);
        assertEquals(100.0, clipped[2], EPS);
        assertEquals(100.0, clipped[3], EPS);
    }

    @Test
    void imageRectToScreenScalesDimensions() {
        CoordinateMapper mapper = new CoordinateMapper(200, 100, 100, 100);
        double[] rect = mapper.imageRectToScreen(10, 20, 40, 60);
        assertArrayEquals(new double[]{5.0, 35.0, 20.0, 30.0}, rect, EPS);
    }
}
