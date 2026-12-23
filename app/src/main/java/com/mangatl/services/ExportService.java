package com.mangatl.services;

import com.mangatl.exceptions.FormatException;
import com.mangatl.formats.FormatHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;

/**
 * ExportService carga paginas desde un archivo de entrada y exporta paginas
 * procesadas al formato deseado usando el FormatHandler correspondiente.
 */
public class ExportService {

    // Logger para registrar cargas y exportaciones
    private static final Logger logger = LoggerFactory.getLogger(ExportService.class);

    /**
     * Crea el servicio de exportacion.
     */
    public ExportService() {
        // Sin estado interno: los handlers se obtienen por formato en cada operacion
    }

    /**
     * Carga todas las paginas de un archivo (imagen, PDF o CBZ).
     * @param inputFile archivo de entrada
     * @return lista de imagenes de pagina
     * @throws FormatException si el formato no esta soportado o no se pudieron extraer paginas
     */
    public List<BufferedImage> loadPages(File inputFile) throws FormatException {
        // Seleccionamos el handler segun la extension del archivo
        FormatHandler handler = FormatHandlerFactory.forFile(inputFile);
        // Extraemos las paginas
        List<BufferedImage> pages = handler.extractPages(inputFile);
        if (pages == null || pages.isEmpty()) {
            throw new FormatException("no se pudieron extraer paginas de " + inputFile.getAbsolutePath());
        }
        // Registramos cuantas paginas se cargaron
        logger.info("Cargadas {} paginas desde {}", pages.size(), inputFile.getName());
        return pages;
    }

    /**
     * Exporta las paginas procesadas al archivo de salida indicado.
     * @param pages paginas a escribir
     * @param outputFile archivo destino (su extension define el formato)
     * @throws FormatException si no hay paginas o la escritura falla
     */
    public void export(List<BufferedImage> pages, File outputFile) throws FormatException {
        // Validamos que haya paginas para exportar
        if (pages == null || pages.isEmpty()) {
            throw new FormatException("no hay paginas para exportar");
        }
        // Seleccionamos el handler segun la extension de salida
        FormatHandler handler = FormatHandlerFactory.forFile(outputFile);
        // Aseguramos que exista la carpeta destino
        File parent = outputFile.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new FormatException("no se pudo crear la carpeta de destino: " + parent.getAbsolutePath());
        }
        // Delegamos la reconstruccion en el handler
        handler.reconstruct(outputFile, pages, outputFile);
        // Registramos la exportacion exitosa
        logger.info("Exportadas {} paginas a {}", pages.size(), outputFile.getAbsolutePath());
    }
}
