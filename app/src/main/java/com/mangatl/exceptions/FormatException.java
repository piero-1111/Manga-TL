package com.mangatl.exceptions;

/**
 * FormatException representa un fallo al leer, extraer o reconstruir
 * archivos de manga (imagen, PDF o CBZ).
 */
public class FormatException extends Exception {

    /**
     * Crea una excepcion de formato con un mensaje descriptivo.
     * @param message descripcion del fallo
     */
    public FormatException(String message) {
        // Propagamos el mensaje al constructor de Exception
        super(message);
    }

    /**
     * Crea una excepcion de formato conservando la causa original.
     * @param message descripcion del fallo
     * @param cause excepcion que origino el problema
     */
    public FormatException(String message, Throwable cause) {
        // Conservamos la causa para poder registrarla en los logs
        super(message, cause);
    }
}
