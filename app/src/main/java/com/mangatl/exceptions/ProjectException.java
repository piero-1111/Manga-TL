package com.mangatl.exceptions;

/**
 * ProjectException representa un fallo al guardar, cargar o listar
 * proyectos persistidos de MangaTL.
 */
public class ProjectException extends Exception {

    /**
     * Crea una excepcion con el mensaje indicado.
     * @param message descripcion del fallo
     */
    public ProjectException(String message) {
        // Delegamos en el constructor de Exception
        super(message);
    }

    /**
     * Crea una excepcion con mensaje y causa original.
     * @param message descripcion del fallo
     * @param cause excepcion que lo provoco
     */
    public ProjectException(String message, Throwable cause) {
        // Conservamos la causa para no perder el detalle tecnico
        super(message, cause);
    }
}
