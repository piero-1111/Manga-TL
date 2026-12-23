package com.mangatl.formats;

import com.mangatl.exceptions.FormatException;
import com.mangatl.services.FormatHandlerFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de los FormatHandler (imagen, CBZ, PDF) y de la fabrica de formatos.
 */
class FormatHandlersTest {

    /**
     * Crea una imagen de prueba de color solido.
     * @param width ancho
     * @param height alto
     * @param color color de relleno
     * @return imagen RGB
     */
    static BufferedImage solidImage(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    @Test
    void imageHandlerRoundTripPng(@TempDir Path tempDir) throws Exception {
        // Escribimos un PNG de entrada con ImageIO
        File input = tempDir.resolve("page.png").toFile();
        ImageIO.write(solidImage(32, 24, Color.BLUE), "png", input);
        ImageHandler handler = new ImageHandler();
        // Extraemos la unica pagina
        List<BufferedImage> pages = handler.extractPages(input);
        assertEquals(1, pages.size());
        assertEquals(32, pages.get(0).getWidth());
        assertEquals(24, pages.get(0).getHeight());
        // Reconstruimos en un archivo nuevo y verificamos que sea legible
        File output = tempDir.resolve("out.png").toFile();
        handler.reconstruct(input, pages, output);
        assertTrue(output.length() > 0);
        BufferedImage readBack = ImageIO.read(output);
        assertEquals(32, readBack.getWidth());
        assertEquals(24, readBack.getHeight());
    }

    @Test
    void imageHandlerThrowsOnMissingFile(@TempDir Path tempDir) {
        // Un archivo inexistente debe lanzar FormatException
        ImageHandler handler = new ImageHandler();
        assertThrows(FormatException.class, () -> handler.extractPages(tempDir.resolve("no-existe.png").toFile()));
    }

    @Test
    void imageHandlerThrowsOnUnsupportedFormat(@TempDir Path tempDir) throws Exception {
        // Un archivo con bytes aleatorios no puede leerse como imagen
        File garbage = tempDir.resolve("basura.png").toFile();
        java.nio.file.Files.writeString(garbage.toPath(), "esto no es una imagen");
        ImageHandler handler = new ImageHandler();
        assertThrows(FormatException.class, () -> handler.extractPages(garbage));
    }

    @Test
    void imageHandlerReconstructFailsWithoutPages(@TempDir Path tempDir) {
        // Sin paginas la reconstruccion debe fallar con FormatException
        ImageHandler handler = new ImageHandler();
        File output = tempDir.resolve("out.png").toFile();
        assertThrows(FormatException.class, () -> handler.reconstruct(null, List.of(), output));
    }

    @Test
    void cbzHandlerRoundTripPreservesPagesAndOrder(@TempDir Path tempDir) throws Exception {
        // Creamos un CBZ con dos paginas de distinto tamano
        File cbz = tempDir.resolve("manga.cbz").toFile();
        CbzHandler handler = new CbzHandler();
        List<BufferedImage> pages = List.of(
                solidImage(16, 20, Color.RED),
                solidImage(30, 40, Color.GREEN));
        handler.reconstruct(cbz, pages, cbz);
        // Extraemos y verificamos orden y dimensiones
        List<BufferedImage> extracted = handler.extractPages(cbz);
        assertEquals(2, extracted.size());
        assertEquals(16, extracted.get(0).getWidth());
        assertEquals(20, extracted.get(0).getHeight());
        assertEquals(30, extracted.get(1).getWidth());
        assertEquals(40, extracted.get(1).getHeight());
    }

    @Test
    void cbzHandlerRoundTripWithDifferentOutputFile(@TempDir Path tempDir) throws Exception {
        // Verificamos que la reconstruccion use el archivo de salida indicado
        File output = tempDir.resolve("salida.cbz").toFile();
        CbzHandler handler = new CbzHandler();
        handler.reconstruct(null, List.of(solidImage(10, 10, Color.BLACK)), output);
        assertTrue(output.length() > 0);
        assertEquals(1, handler.extractPages(output).size());
    }

    @Test
    void cbzHandlerReadsMixedJpgAndWebpPages(@TempDir Path tempDir) throws Exception {
        // Un CBZ real puede mezclar JPG y WebP; ambas deben extraerse en orden
        File cbz = tempDir.resolve("mixto.cbz").toFile();
        byte[] webp = java.util.Base64.getDecoder().decode(
                "UklGRhwAAABXRUJQVlA4TA8AAAAvA8AAAAcQ/Y/+ByKi/wEA");
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(
                new java.io.FileOutputStream(cbz))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("1.jpg"));
            ImageIO.write(solidImage(12, 18, Color.RED), "jpg", zip);
            zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("2.webp"));
            zip.write(webp);
            zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("3.png"));
            ImageIO.write(solidImage(14, 22, Color.BLUE), "png", zip);
            zip.closeEntry();
        }
        CbzHandler handler = new CbzHandler();
        List<BufferedImage> extracted = handler.extractPages(cbz);
        assertEquals(3, extracted.size(), "Debe leer JPG, WebP y PNG del CBZ");
        assertEquals(12, extracted.get(0).getWidth());
        assertEquals(4, extracted.get(1).getWidth());
        assertEquals(14, extracted.get(2).getWidth());
    }

    @Test
    void cbzHandlerThrowsOnInvalidZip(@TempDir Path tempDir) throws Exception {
        // Un archivo que no es ZIP debe lanzar FormatException
        File invalid = tempDir.resolve("roto.cbz").toFile();
        java.nio.file.Files.writeString(invalid.toPath(), "no es un zip");
        CbzHandler handler = new CbzHandler();
        assertThrows(FormatException.class, () -> handler.extractPages(invalid));
    }

    @Test
    void cbzHandlerReconstructFailsWithoutPages(@TempDir Path tempDir) {
        // Sin paginas no se puede construir el CBZ
        CbzHandler handler = new CbzHandler();
        assertThrows(FormatException.class, () -> handler.reconstruct(null, List.of(), tempDir.resolve("x.cbz").toFile()));
    }

    @Test
    void pdfHandlerRoundTripPreservesPageCountAndSize(@TempDir Path tempDir) throws Exception {
        // Creamos un PDF con dos paginas y lo volvemos a leer
        File pdf = tempDir.resolve("manga.pdf").toFile();
        PdfHandler handler = new PdfHandler();
        List<BufferedImage> pages = List.of(
                solidImage(100, 150, Color.WHITE),
                solidImage(120, 180, Color.YELLOW));
        handler.reconstruct(pdf, pages, pdf);
        assertTrue(pdf.length() > 0);
        List<BufferedImage> extracted = handler.extractPages(pdf);
        assertEquals(2, extracted.size());
        // El renderizado a 150 DPI puede variar 1 pixel por redondeo de puntos
        assertTrue(Math.abs(extracted.get(0).getWidth() - 100) <= 1, "ancho pagina 1");
        assertTrue(Math.abs(extracted.get(0).getHeight() - 150) <= 1, "alto pagina 1");
        assertTrue(Math.abs(extracted.get(1).getWidth() - 120) <= 1, "ancho pagina 2");
        assertTrue(Math.abs(extracted.get(1).getHeight() - 180) <= 1, "alto pagina 2");
    }

    @Test
    void pdfHandlerThrowsOnInvalidFile(@TempDir Path tempDir) throws Exception {
        // Un archivo que no es PDF debe lanzar FormatException
        File invalid = tempDir.resolve("roto.pdf").toFile();
        java.nio.file.Files.writeString(invalid.toPath(), "no es un pdf");
        PdfHandler handler = new PdfHandler();
        assertThrows(FormatException.class, () -> handler.extractPages(invalid));
    }

    @Test
    void pdfHandlerReconstructFailsWithoutPages(@TempDir Path tempDir) {
        // Sin paginas no se puede construir el PDF
        PdfHandler handler = new PdfHandler();
        assertThrows(FormatException.class, () -> handler.reconstruct(null, List.of(), tempDir.resolve("x.pdf").toFile()));
    }

    @Test
    void factorySelectsHandlerByExtension() throws Exception {
        // Verificamos la seleccion de handler para extensiones conocidas
        assertInstanceOf(ImageHandler.class, FormatHandlerFactory.forFile(new File("pagina.PNG")));
        assertInstanceOf(ImageHandler.class, FormatHandlerFactory.forFile(new File("pagina.jpg")));
        assertInstanceOf(PdfHandler.class, FormatHandlerFactory.forFile(new File("tomo.pdf")));
        assertInstanceOf(CbzHandler.class, FormatHandlerFactory.forFile(new File("tomo.cbz")));
        assertInstanceOf(CbzHandler.class, FormatHandlerFactory.forFile(new File("tomo.zip")));
        // Extensiones desconocidas o nulas deben fallar
        assertThrows(FormatException.class, () -> FormatHandlerFactory.forFile(new File("archivo.txt")));
        assertThrows(FormatException.class, () -> FormatHandlerFactory.forFile(new File("sin_extension")));
        assertThrows(FormatException.class, () -> FormatHandlerFactory.forFile(null));
    }

    @Test
    void factoryExtensionOfNormalizesCase() {
        // Verificamos la extraccion de extension en minusculas
        assertEquals("pdf", FormatHandlerFactory.extensionOf(new File("Tomo.PDF")));
        assertEquals("cbz", FormatHandlerFactory.extensionOf(new File("a.b.cbz")));
        assertEquals("", FormatHandlerFactory.extensionOf(new File("sin_extension")));
        assertEquals("", FormatHandlerFactory.extensionOf(new File("punto.")));
        assertEquals("", FormatHandlerFactory.extensionOf(null));
    }
}
