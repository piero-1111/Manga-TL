package com.mangatl.models;

/**
 * ProcessingMetadata guarda la procedencia y fecha de las etapas de OCR/traduccion
 * sin incluir secretos ni credenciales.
 */
public class ProcessingMetadata {

    // Proveedor usado en la ultima etapa (ocr o traduccion)
    private String provider;
    // Fecha de la ultima actualizacion en milisegundos
    private long timestamp;
    // Estado o nota de la ultima etapa
    private String state;
    // Detalle textual adicional (sin secretos)
    private String note;

    /**
     * Crea metadatos vacios.
     */
    public ProcessingMetadata() {
        this.provider = "";
        this.timestamp = 0L;
        this.state = "";
        this.note = "";
    }

    /**
     * Devuelve el proveedor.
     * @return proveedor
     */
    public String getProvider() {
        return provider;
    }

    /**
     * Establece el proveedor.
     * @param provider nombre o identificador del proveedor
     */
    public void setProvider(String provider) {
        this.provider = provider == null ? "" : provider.trim();
    }

    /**
     * Devuelve la marca de tiempo.
     * @return epoch en milisegundos
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * Establece la marca de tiempo.
     * @param timestamp epoch en milisegundos
     */
    public void setTimestamp(long timestamp) {
        this.timestamp = Math.max(0L, timestamp);
    }

    /**
     * Devuelve el estado de procesamiento.
     * @return estado
     */
    public String getState() {
        return state;
    }

    /**
     * Establece el estado de procesamiento.
     * @param state estado textual
     */
    public void setState(String state) {
        this.state = state == null ? "" : state.trim();
    }

    /**
     * Devuelve la nota de procesamiento.
     * @return nota
     */
    public String getNote() {
        return note;
    }

    /**
     * Establece la nota de procesamiento.
     * @param note nota textual sin secretos
     */
    public void setNote(String note) {
        this.note = note == null ? "" : note.trim();
    }

    /**
     * Crea una copia independiente de los metadatos.
     * @return copia de ProcessingMetadata
     */
    public ProcessingMetadata copy() {
        ProcessingMetadata copy = new ProcessingMetadata();
        copy.provider = provider;
        copy.timestamp = timestamp;
        copy.state = state;
        copy.note = note;
        return copy;
    }
}
