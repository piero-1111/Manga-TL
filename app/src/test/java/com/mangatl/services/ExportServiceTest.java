package com.mangatl.services;

import com.mangatl.exceptions.FormatException;
import com.mangatl.models.Bubble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de ExportService: carga de archivos y exportacion a distintos formatos.
 */
class ExportServiceTest {

    /**
     * Crea una imagen de color solido.
     * @param width ancho
     * @param height alto
     * @param color color de relleno
     * @return imagen RGB
     */
    private BufferedImage solidImage(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    @Test
    void exportAndLoadCbzRoundTrip(@TempDir Path tempDir) throws Exception {
        // Exportamos dos paginas a CBZ y las volvemos a cargar
        ExportService service = new ExportService();
        File output = tempDir.resolve("traducido.cbz").toFile();
        service.export(List.of(solidImage(20, 30, Color.RED), solidImage(25, 35, Color.BLUE)), output);
        assertTrue(output.length() > 0);
        List<BufferedImage> loaded = service.loadPages(output);
        assertEquals(2, loaded.size());
        assertEquals(20, loaded.get(0).getWidth());
        assertEquals(35, loaded.get(1).getHeight());
    }

    @Test
    void exportAndLoadPdfRoundTrip(@TempDir Path tempDir) throws Exception {
        // Exportamos a PDF y verificamos la carga posterior
        ExportService service = new ExportService();
        File output = tempDir.resolve("traducido.pdf").toFile();
        service.export(List.of(solidImage(80, 120, Color.WHITE)), output);
        List<BufferedImage> loaded = service.loadPages(output);
        assertEquals(1, loaded.size());
        // El renderizado a 150 DPI puede variar 1 pixel por redondeo de puntos
        assertTrue(Math.abs(loaded.get(0).getWidth() - 80) <= 1);
        assertTrue(Math.abs(loaded.get(0).getHeight() - 120) <= 1);
    }

    @Test
    void composedTranslationsExportCorrectlyToJpgAndPdf(@TempDir Path tempDir) throws Exception {
        // Una pagina con globo traducido debe poder exportarse a JPG y PDF sin errores de color
        BufferedImage base = solidImage(80, 120, Color.RED);
        Bubble bubble = new Bubble("1", 10, 10, 60, 30, "こんにちは", "Hola", false);
        BufferedImage composed = com.mangatl.ui.components.BubbleRenderer.render(base, List.of(bubble));
        ExportService service = new ExportService();
        File jpg = tempDir.resolve("pagina.jpg").toFile();
        service.export(List.of(composed), jpg);
        assertTrue(jpg.length() > 0);
        assertEquals(80, service.loadPages(jpg).get(0).getWidth());
        File pdf = tempDir.resolve("pagina.pdf").toFile();
        service.export(List.of(composed), pdf);
        assertTrue(pdf.length() > 0);
    }

    @Test
    void exportAndLoadImageRoundTrip(@TempDir Path tempDir) throws Exception {
        // Exportamos a PNG y verificamos la carga posterior
        ExportService service = new ExportService();
        File output = tempDir.resolve("pagina.png").toFile();
        service.export(List.of(solidImage(40, 50, Color.MAGENTA)), output);
        List<BufferedImage> loaded = service.loadPages(output);
        assertEquals(1, loaded.size());
        assertEquals(40, loaded.get(0).getWidth());
    }

    @Test
    void exportCreatesMissingParentDirectories(@TempDir Path tempDir) throws Exception {
        // La carpeta destino no existe y debe crearse automaticamente
        ExportService service = new ExportService();
        File output = tempDir.resolve("sub").resolve("carpeta").resolve("salida.cbz").toFile();
        service.export(List.of(solidImage(10, 10, Color.BLACK)), output);
        assertTrue(output.isFile());
        assertFalse(output.length() == 0);
    }

    @Test
    void exportFailsWithoutPages(@TempDir Path tempDir) {
        // Sin paginas debe lanzar FormatException
        ExportService service = new ExportService();
        assertThrows(FormatException.class, () -> service.export(List.of(), tempDir.resolve("x.cbz").toFile()));
        assertThrows(FormatException.class, () -> service.export(null, tempDir.resolve("x.cbz").toFile()));
    }

    @Test
    void exportFailsWithUnsupportedExtension(@TempDir Path tempDir) {
        // Una extension no soportada debe lanzar FormatException
        ExportService service = new ExportService();
        assertThrows(FormatException.class, () -> service.export(List.of(solidImage(5, 5, Color.BLACK)), tempDir.resolve("x.txt").toFile()));
    }

    @Test
    void loadFailsForMissingFile(@TempDir Path tempDir) {
        // Un archivo inexistente debe lanzar FormatException
        ExportService service = new ExportService();
        assertThrows(FormatException.class, () -> service.loadPages(tempDir.resolve("no-existe.cbz").toFile()));
    }
}
