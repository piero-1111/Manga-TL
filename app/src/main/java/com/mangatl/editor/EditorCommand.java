package com.mangatl.editor;

/**
 * EditorCommand representa una operacion reversible sobre el documento/pagina.
 * execute() y undo() deben restaurar exactamente el estado relevante.
 */
public interface EditorCommand {

    /**
     * Aplica el comando.
     */
    void execute();

    /**
     * Revierte exactamente el efecto de execute().
     */
    void undo();

    /**
     * Devuelve una descripcion breve para la interfaz y el historial.
     * @return descripcion legible
     */
    String description();
}
