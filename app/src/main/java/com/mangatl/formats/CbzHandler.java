package com.mangatl.formats;

import com.mangatl.exceptions.FormatException;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;

/**
 * CbzHandler implementa FormatHandler para archivos CBZ (ZIP de imagenes).
 * Extrae las imagenes internas en orden alfabetico y permite reconstruir un
 * CBZ escribiendo cada pagina como PNG dentro de un ZIP.
 */
public class CbzHandler implements FormatHandler {

    // Logger para registrar informacion y errores en tiempo de ejecucion
    private static final Logger logger = LoggerFactory.getLogger(CbzHandler.class);

    /**
     * Constructor por defecto.
     */
    public CbzHandler() {
        // No hay estado interno
    }

    /**
     * Extrae las imagenes contenidas en el CBZ/ZIP ordenadas por nombre.
     *
     * @param file archivo CBZ (ZIP) de entrada
     * @return lista de BufferedImage con las imagenes extraidas en orden
     * @throws FormatException si el archivo no es un ZIP valido o no contiene imagenes
     */
    @Override
    public List<BufferedImage> extractPages(File file) throws FormatException {
        if (file == null || !file.isFile()) {
            throw new FormatException("archivo CBZ inexistente: " + file);
        }
        List<BufferedImage> pages = new ArrayList<>();
        ZipFile zip = null;
        try {
            // Abrimos el archivo ZIP/CBZ
            zip = new ZipFile(file);
            // Recolectamos las entradas en una lista para poder ordenarlas
            List<ZipArchiveEntry> entries = new ArrayList<>();
            Enumeration<ZipArchiveEntry> en = zip.getEntries();
            while (en.hasMoreElements()) {
                entries.add(en.nextElement());
            }
            // Ordenamos por nombre para mantener el orden de paginas
            Collections.sort(entries, Comparator.comparing(ZipArchiveEntry::getName));

            // Iteramos las entradas no-directorio y leemos las imagenes
            for (ZipArchiveEntry entry : entries) {
                if (entry.isDirectory()) {
                    continue;
                }
                try (InputStream is = zip.getInputStream(entry)) {
                    BufferedImage img = ImageIO.read(is);
                    if (img != null) {
                        pages.add(img);
                    } else {
                        // Una entrada que no es imagen se registra pero no aborta el proceso
                        logger.warn("CbzHandler.extractPages: entrada no es imagen o formato no soportado: {}", entry.getName());
                    }
                } catch (Exception e) {
                    // Si falla una entrada, registramos y continuamos con las demas
                    logger.warn("CbzHandler.extractPages: error leyendo entrada {}", entry.getName(), e);
                }
            }
            if (pages.isEmpty()) {
                throw new FormatException("el CBZ no contiene imagenes legibles: " + file.getName());
            }
            return pages;
        } catch (FormatException e) {
            // Registramos y propagamos errores de formato ya generados
            logger.error("CbzHandler.extractPages: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            // Cualquier error al abrir/leer el ZIP se registra y se propaga
            logger.error("CbzHandler.extractPages: error abriendo CBZ: {}", file.getAbsolutePath(), e);
            throw new FormatException("no se pudo leer el CBZ " + file.getName() + ": " + e.getMessage(), e);
        } finally {
            // Cerramos el ZipFile si fue abierto
            if (zip != null) {
                try {
                    zip.close();
                } catch (Exception e) {
                    logger.warn("CbzHandler.extractPages: error cerrando el ZipFile: {}", e.getMessage());
                }
            }
        }
    }

    /**
     * Reconstruye un CBZ (ZIP) escribiendo cada BufferedImage como PNG dentro del ZIP.
     *
     * @param originalFile archivo original (opcional) usado como referencia
     * @param pages lista de BufferedImage que representan las paginas
     * @param outputFile archivo CBZ/ZIP de salida
     * @throws FormatException si no hay paginas o la escritura falla
     */
    @Override
    public void reconstruct(File originalFile, List<BufferedImage> pages, File outputFile) throws FormatException {
        if (pages == null || pages.isEmpty()) {
            throw new FormatException("CbzHandler.reconstruct: lista de paginas vacia");
        }
        if (outputFile == null) {
            throw new FormatException("CbzHandler.reconstruct: archivo de salida nulo");
        }
        // Aseguramos que exista la carpeta destino
        File parent = outputFile.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new FormatException("no se pudo crear la carpeta de destino: " + parent.getAbsolutePath());
        }

        ZipArchiveOutputStream zipOut = null;
        try {
            // Creamos el ZIP de salida
            zipOut = new ZipArchiveOutputStream(outputFile);
            // Iteramos las paginas y escribimos cada una como PNG
            for (int i = 0; i < pages.size(); i++) {
                BufferedImage img = pages.get(i);
                String entryName = String.format("page_%03d.png", i + 1);

                // Convertimos la imagen a bytes PNG usando ImageIO
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                if (!ImageIO.write(img, "png", baos)) {
                    throw new FormatException("no se pudo codificar la pagina " + (i + 1) + " como PNG");
                }
                byte[] bytes = baos.toByteArray();

                // Creamos la entrada ZIP y escribimos los bytes
                ZipArchiveEntry entry = new ZipArchiveEntry(entryName);
                entry.setSize(bytes.length);
                zipOut.putArchiveEntry(entry);
                zipOut.write(bytes);
                zipOut.closeArchiveEntry();
            }
            // Finalizamos la escritura del ZIP
            zipOut.finish();
            logger.info("CBZ reconstruido con {} paginas en {}", pages.size(), outputFile.getAbsolutePath());
        } catch (FormatException e) {
            // Registramos y propagamos errores de formato ya generados
            logger.error("CbzHandler.reconstruct: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            // Cualquier error de escritura se registra y se propaga
            logger.error("CbzHandler.reconstruct: error generando CBZ en {}", outputFile.getAbsolutePath(), e);
            throw new FormatException("no se pudo escribir el CBZ " + outputFile.getName() + ": " + e.getMessage(), e);
        } finally {
            // Cerramos el stream de salida
            if (zipOut != null) {
                try {
                    zipOut.close();
                } catch (Exception e) {
                    logger.warn("CbzHandler.reconstruct: error cerrando ZipArchiveOutputStream: {}", e.getMessage());
                }
            }
        }
    }
}
