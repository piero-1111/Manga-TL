package com.mangatl.exceptions;

/**
 * OcrException representa un fallo durante la deteccion de globos o texto por OCR.
 * Se propaga desde los OcrProvider hacia TranslationController y la UI.
 */
public class OcrException extends Exception {

    /**
     * Crea una excepcion de OCR con un mensaje descriptivo.
     * @param message descripcion del fallo
     */
    public OcrException(String message) {
        // Propagamos el mensaje al constructor de Exception
        super(message);
    }

    /**
     * Crea una excepcion de OCR conservando la causa original.
     * @param message descripcion del fallo
     * @param cause excepcion que origino el problema
     */
    public OcrException(String message, Throwable cause) {
        // Conservamos la causa para poder registrarla en los logs
        super(message, cause);
    }
}
