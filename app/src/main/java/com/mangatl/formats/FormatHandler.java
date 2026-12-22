package com.mangatl.formats;

import com.mangatl.exceptions.FormatException;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;

/**
 * FormatHandler define el contrato para los handlers de formato de archivo.
 * Esta interfaz forma parte del patron Strategy y abstrae la extraccion y
 * reconstruccion de archivos de manga (PDF, CBZ, imagenes, etc.).
 * Cada implementacion concreta extrae paginas como BufferedImage y reconstruye
 * el archivo de salida en el formato correspondiente.
 */
public interface FormatHandler {

    /**
     * Extrae las paginas del archivo proporcionado como imagenes.
     *
     * @param file archivo de entrada (por ejemplo .pdf, .cbz o imagen)
     * @return lista de BufferedImage con cada pagina extraida
     * @throws FormatException si el archivo no se puede leer o el formato es invalido
     */
    List<BufferedImage> extractPages(File file) throws FormatException;

    /**
     * Reconstruye un archivo de salida usando las paginas procesadas.
     *
     * @param originalFile archivo original que sirve como referencia de formato
     * @param pages lista de BufferedImage que representan las paginas procesadas
     * @param outputFile archivo destino donde se escribira la reconstruccion
     * @throws FormatException si las paginas son invalidas o la escritura falla
     */
    void reconstruct(File originalFile, List<BufferedImage> pages, File outputFile) throws FormatException;
}
