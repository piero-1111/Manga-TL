package com.mangatl.formats;

import com.mangatl.exceptions.FormatException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * PdfHandler implementa FormatHandler para archivos PDF usando Apache PDFBox.
 * Extrae cada pagina del PDF como BufferedImage mediante PDFRenderer y
 * reconstruye un PDF a partir de una lista de imagenes.
 */
public class PdfHandler implements FormatHandler {

    // Logger para registrar informacion y errores en tiempo de ejecucion
    private static final Logger logger = LoggerFactory.getLogger(PdfHandler.class);
    // Resolucion de renderizado de paginas PDF a imagen
    private static final float RENDER_DPI = 150f;

    /**
     * Constructor por defecto.
     */
    public PdfHandler() {
        // No hay estado interno
    }

    /**
     * Extrae las paginas del PDF renderizandolas a 150 DPI.
     *
     * @param file archivo PDF de entrada
     * @return lista de BufferedImage con cada pagina renderizada
     * @throws FormatException si el PDF no se puede abrir o renderizar
     */
    @Override
    public List<BufferedImage> extractPages(File file) throws FormatException {
        if (file == null || !file.isFile()) {
            throw new FormatException("archivo PDF inexistente: " + file);
        }
        List<BufferedImage> pages = new ArrayList<>();
        PDDocument document = null;
        try {
            // Abrimos el PDF desde el archivo
            document = Loader.loadPDF(file);
            PDFRenderer renderer = new PDFRenderer(document);
            int pageCount = document.getNumberOfPages();
            for (int i = 0; i < pageCount; i++) {
                // Renderizamos cada pagina a 150 DPI
                BufferedImage image = renderer.renderImageWithDPI(i, RENDER_DPI);
                pages.add(image);
            }
            if (pages.isEmpty()) {
                throw new FormatException("el PDF no contiene paginas: " + file.getName());
            }
            logger.info("Extraidas {} paginas del PDF {}", pages.size(), file.getName());
            return pages;
        } catch (FormatException e) {
            // Registramos y propagamos errores de formato ya generados
            logger.error("PdfHandler.extractPages: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            // Cualquier error de lectura se registra y se propaga
            logger.error("PdfHandler.extractPages: error al procesar PDF: {}", file.getAbsolutePath(), e);
            throw new FormatException("no se pudo leer el PDF " + file.getName() + ": " + e.getMessage(), e);
        } finally {
            // Cerramos el documento si fue abierto
            if (document != null) {
                try {
                    document.close();
                } catch (Exception e) {
                    logger.warn("PdfHandler.extractPages: error cerrando el documento PDF: {}", e.getMessage());
                }
            }
        }
    }

    /**
     * Reconstruye un PDF a partir de una lista de BufferedImage.
     * Cada imagen se dibuja a tamano completo en su propia pagina.
     *
     * @param originalFile archivo original (opcional) usado como referencia
     * @param pages lista de BufferedImage que representan las paginas
     * @param outputFile archivo destino donde se escribira el PDF resultante
     * @throws FormatException si no hay paginas o la escritura falla
     */
    @Override
    public void reconstruct(File originalFile, List<BufferedImage> pages, File outputFile) throws FormatException {
        if (pages == null || pages.isEmpty()) {
            throw new FormatException("PdfHandler.reconstruct: lista de paginas vacia");
        }
        if (outputFile == null) {
            throw new FormatException("PdfHandler.reconstruct: archivo de salida nulo");
        }
        // Aseguramos que exista la carpeta destino
        File parent = outputFile.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new FormatException("no se pudo crear la carpeta de destino: " + parent.getAbsolutePath());
        }

        PDDocument document = null;
        try {
            // Creamos un documento PDF vacio
            document = new PDDocument();
            for (BufferedImage image : pages) {
                // Convertimos los pixeles de la imagen a puntos para que el PDF
                // se renderice de nuevo a RENDER_DPI con las mismas dimensiones
                float pageWidth = image.getWidth() * 72f / RENDER_DPI;
                float pageHeight = image.getHeight() * 72f / RENDER_DPI;
                // Creamos una pagina del tamano proporcional de la imagen
                PDRectangle rect = new PDRectangle(pageWidth, pageHeight);
                PDPage page = new PDPage(rect);
                document.addPage(page);

                // Convertimos la BufferedImage a PDImageXObject sin perdida
                PDImageXObject pdImage = LosslessFactory.createFromImage(document, image);

                // Dibujamos la imagen ocupando toda la pagina
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.drawImage(pdImage, 0, 0, pageWidth, pageHeight);
                }
            }
            // Guardamos el documento en el archivo de salida
            document.save(outputFile);
            logger.info("PDF reconstruido con {} paginas en {}", pages.size(), outputFile.getAbsolutePath());
        } catch (Exception e) {
            // Cualquier error de escritura se registra y se propaga
            logger.error("PdfHandler.reconstruct: error reconstruyendo PDF en {}", outputFile.getAbsolutePath(), e);
            throw new FormatException("no se pudo escribir el PDF " + outputFile.getName() + ": " + e.getMessage(), e);
        } finally {
            // Cerramos el documento si fue creado
            if (document != null) {
                try {
                    document.close();
                } catch (Exception e) {
                    logger.warn("PdfHandler.reconstruct: error cerrando el documento PDF de salida: {}", e.getMessage());
                }
            }
        }
    }
}
