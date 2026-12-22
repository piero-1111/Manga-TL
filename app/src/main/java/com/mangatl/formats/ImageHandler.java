package com.mangatl.formats;

import com.mangatl.exceptions.FormatException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ImageHandler implementa FormatHandler para archivos que ya son imagenes.
 * Maneja formatos simples donde cada archivo representa una unica pagina
 * (jpg, png, webp, bmp, gif). Extrae con ImageIO y reconstruye escribiendo
 * la imagen en el formato detectado desde la extension del archivo original.
 */
public class ImageHandler implements FormatHandler {

    // Logger para registrar informacion y errores en tiempo de ejecucion
    private static final Logger logger = LoggerFactory.getLogger(ImageHandler.class);

    /**
     * Constructor por defecto.
     */
    public ImageHandler() {
        // Esta clase no tiene estado interno
    }

    /**
     * Extrae la unica pagina de un archivo de imagen usando ImageIO.read().
     *
     * @param file archivo de imagen de entrada
     * @return lista con una unica BufferedImage
     * @throws FormatException si la imagen no se puede leer o decodificar
     */
    @Override
    public List<BufferedImage> extractPages(File file) throws FormatException {
        // Validamos la entrada antes de leer
        if (file == null || !file.isFile()) {
            throw new FormatException("archivo de imagen inexistente: " + file);
        }
        try {
            // Leemos la imagen con ImageIO
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                // ImageIO devuelve null si no encontro un lector para el formato
                throw new FormatException("no se pudo leer la imagen o formato no soportado: " + file.getAbsolutePath());
            }
            // Devolvemos una lista con la unica imagen leida
            List<BufferedImage> pages = new ArrayList<>();
            pages.add(image);
            return pages;
        } catch (FormatException e) {
            // Registramos y propagamos errores de formato ya generados
            logger.error("ImageHandler.extractPages: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            // Cualquier fallo de lectura se registra y se propaga como FormatException
            logger.error("ImageHandler.extractPages: error leyendo la imagen: {}", file.getAbsolutePath(), e);
            throw new FormatException("no se pudo leer la imagen " + file.getName() + ": " + e.getMessage(), e);
        }
    }

    /**
     * Reconstruye el archivo de salida escribiendo la primera BufferedImage de la lista
     * en el formato determinado por la extension del archivo original.
     *
     * @param originalFile archivo original que sirve para detectar la extension
     * @param pages lista de paginas procesadas (se usa la primera)
     * @param outputFile archivo destino donde se escribira la imagen reconstruida
     * @throws FormatException si no hay paginas o no se puede escribir el archivo
     */
    @Override
    public void reconstruct(File originalFile, List<BufferedImage> pages, File outputFile) throws FormatException {
        // Validamos que existan paginas y archivo destino
        if (pages == null || pages.isEmpty()) {
            throw new FormatException("ImageHandler.reconstruct: lista de paginas vacia");
        }
        if (outputFile == null) {
            throw new FormatException("ImageHandler.reconstruct: archivo de salida nulo");
        }

        // Tomamos la primera pagina como la imagen a escribir
        BufferedImage image = pages.get(0);

        // Detectamos la extension del archivo original para elegir el formato de salida
        String fileName = originalFile != null ? originalFile.getName() : outputFile.getName();
        String ext = "png"; // formato por defecto
        if (fileName != null) {
            int idx = fileName.lastIndexOf('.');
            if (idx > 0 && idx < fileName.length() - 1) {
                ext = fileName.substring(idx + 1).toLowerCase(Locale.ROOT);
            }
        }
        // Normalizamos variantes comunes
        if (ext.equals("jpeg")) {
            ext = "jpg";
        }
        if (!ext.equals("jpg") && !ext.equals("png")
                && !ext.equals("bmp") && !ext.equals("gif")) {
            // Si la extension no es soportada explicitamente, usamos png como fallback
            ext = "png";
        }

        // Aseguramos que exista la carpeta destino
        File parent = outputFile.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new FormatException("no se pudo crear la carpeta de destino: " + parent.getAbsolutePath());
        }

        // Intentamos escribir la imagen en el archivo de salida
        try {
            boolean ok = ImageIO.write(image, ext, outputFile);
            if (!ok) {
                // ImageIO.write devuelve false si no encontro un writer para el formato
                throw new FormatException("no hay ImageWriter disponible para el formato '" + ext + "'");
            }
            logger.info("Imagen reconstruida en {}", outputFile.getAbsolutePath());
        } catch (FormatException e) {
            // Propagamos el error de formato ya registrado
            throw e;
        } catch (Exception e) {
            // Cualquier fallo de escritura se registra y se propaga
            logger.error("ImageHandler.reconstruct: error escribiendo la imagen en {}", outputFile.getAbsolutePath(), e);
            throw new FormatException("no se pudo escribir la imagen " + outputFile.getName() + ": " + e.getMessage(), e);
        }
    }
}
