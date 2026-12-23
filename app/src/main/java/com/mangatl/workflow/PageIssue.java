package com.mangatl.workflow;

/**
 * PageIssue describe una incidencia detectable en una pagina o bloque para
 * mostrarla en la lista de incidencias y navegar hasta el elemento afectado.
 */
public final class PageIssue {

    /**
     * Categoria de incidencia.
     */
    public enum Type {
        // Bloque sin traduccion
        UNTRANSLATED,
        // Texto que desborda su caja incluso con la fuente minima
        OVERFLOW,
        // Error de procesamiento registrado en la pagina
        PROCESSING_ERROR
    }

    // Indice de pagina afectado
    private final int pageIndex;
    // ID del bloque afectado (puede ser null para incidencias de pagina)
    private final String blockId;
    // Tipo de incidencia
    private final Type type;
    // Mensaje legible para la interfaz
    private final String message;

    /**
     * Crea una incidencia.
     * @param pageIndex indice de pagina
     * @param blockId id del bloque o null
     * @param type categoria
     * @param message descripcion
     */
    public PageIssue(int pageIndex, String blockId, Type type, String message) {
        this.pageIndex = pageIndex;
        this.blockId = blockId;
        this.type = type;
        this.message = message == null ? "" : message;
    }

    /**
     * Devuelve el indice de pagina.
     * @return indice
     */
    public int getPageIndex() {
        return pageIndex;
    }

    /**
     * Devuelve el ID del bloque afectado.
     * @return id o null
     */
    public String getBlockId() {
        return blockId;
    }

    /**
     * Devuelve el tipo de incidencia.
     * @return tipo
     */
    public Type getType() {
        return type;
    }

    /**
     * Devuelve el mensaje legible.
     * @return mensaje
     */
    public String getMessage() {
        return message;
    }

    /**
     * Devuelve una representacion breve para listas y pruebas.
     * @return texto con pagina, tipo y bloque
     */
    @Override
    public String toString() {
        return "P" + (pageIndex + 1) + " " + type + (blockId != null ? " [" + blockId + "]" : "")
                + ": " + message;
    }
}
