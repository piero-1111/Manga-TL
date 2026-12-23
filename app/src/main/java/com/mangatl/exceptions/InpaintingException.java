package com.mangatl.exceptions;

/**
 * InpaintingException representa un fallo al borrar el texto original
 * de una pagina antes de colocar la traduccion.
 */
public class InpaintingException extends Exception {

    /**
     * Crea una excepcion de inpainting con un mensaje descriptivo.
     * @param message descripcion del fallo
     */
    public InpaintingException(String message) {
        // Propagamos el mensaje al constructor de Exception
        super(message);
    }

    /**
     * Crea una excepcion de inpainting conservando la causa original.
     * @param message descripcion del fallo
     * @param cause excepcion que origino el problema
     */
    public InpaintingException(String message, Throwable cause) {
        // Conservamos la causa para poder registrarla en los logs
        super(message, cause);
    }
}
