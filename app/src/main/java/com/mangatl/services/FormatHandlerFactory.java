package com.mangatl.services;

import com.mangatl.exceptions.FormatException;
import com.mangatl.formats.CbzHandler;
import com.mangatl.formats.FormatHandler;
import com.mangatl.formats.ImageHandler;
import com.mangatl.formats.PdfHandler;

import java.io.File;
import java.util.Locale;

/**
 * FormatHandlerFactory selecciona el FormatHandler adecuado segun la
 * extension del archivo (imagen, PDF o CBZ).
 */
public final class FormatHandlerFactory {

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private FormatHandlerFactory() {
        // No se instancia
    }

    /**
     * Obtiene la extension en minusculas de un archivo.
     * @param file archivo a inspeccionar
     * @return extension sin punto o cadena vacia si no tiene
     */
    public static String extensionOf(File file) {
        // Protegemos contra archivos nulos o sin nombre
        if (file == null || file.getName() == null) {
            return "";
        }
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        // Normalizamos a minusculas para comparar
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * Devuelve el handler adecuado para el archivo indicado.
     * @param file archivo de entrada o salida
     * @return FormatHandler capaz de leer/escribir ese formato
     * @throws FormatException si la extension no esta soportada
     */
    public static FormatHandler forFile(File file) throws FormatException {
        // Validamos que el archivo no sea nulo
        if (file == null) {
            throw new FormatException("archivo nulo: no se puede determinar el formato");
        }
        // Obtenemos la extension normalizada
        String ext = extensionOf(file);
        switch (ext) {
            case "pdf":
                return new PdfHandler();
            case "cbz":
            case "zip":
                return new CbzHandler();
            case "png":
            case "jpg":
            case "jpeg":
            case "bmp":
            case "gif":
                return new ImageHandler();
            default:
                throw new FormatException("formato no soportado: '." + ext + "' (" + file.getName() + ")");
        }
    }
}
