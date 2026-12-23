package com.mangatl.exceptions;

/**
 * TranslationException representa un fallo al traducir texto.
 * Se propaga desde los TranslationProvider hacia TranslationController y la UI.
 */
public class TranslationException extends Exception {

    /**
     * Crea una excepcion de traduccion con un mensaje descriptivo.
     * @param message descripcion del fallo
     */
    public TranslationException(String message) {
        // Propagamos el mensaje al constructor de Exception
        super(message);
    }

    /**
     * Crea una excepcion de traduccion conservando la causa original.
     * @param message descripcion del fallo
     * @param cause excepcion que origino el problema
     */
    public TranslationException(String message, Throwable cause) {
        // Conservamos la causa para poder registrarla en los logs
        super(message, cause);
    }
}
