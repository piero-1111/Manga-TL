package com.mangatl.providers.translation;

/**
 * LocalModelInfo describe un modelo gratuito recomendado para ejecutar
 * traduccion local con Ollama. Incluye tamano aproximado y una nota de uso
 * para ayudar al usuario a elegir segun los recursos de su equipo.
 */
public final class LocalModelInfo {

    // Identificador exacto que espera Ollama (por ejemplo qwen2.5:7b)
    private final String id;
    // Nombre legible para mostrar en la interfaz
    private final String displayName;
    // Tamano aproximado de descarga
    private final String sizeLabel;
    // Descripcion breve de sus ventajas
    private final String description;
    // Indica si es la opcion recomendada por defecto
    private final boolean recommended;

    /**
     * Crea la descripcion de un modelo local recomendado.
     * @param id identificador del modelo en Ollama
     * @param displayName nombre legible
     * @param sizeLabel tamano aproximado de descarga
     * @param description descripcion breve
     * @param recommended true para la opcion recomendada
     */
    public LocalModelInfo(String id, String displayName, String sizeLabel, String description, boolean recommended) {
        this.id = id;
        this.displayName = displayName;
        this.sizeLabel = sizeLabel;
        this.description = description;
        this.recommended = recommended;
    }

    /**
     * Identificador del modelo en Ollama.
     * @return identificador
     */
    public String getId() {
        return id;
    }

    /**
     * Nombre legible del modelo.
     * @return nombre para la interfaz
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Tamano aproximado de descarga.
     * @return tamano legible
     */
    public String getSizeLabel() {
        return sizeLabel;
    }

    /**
     * Descripcion breve del modelo.
     * @return descripcion
     */
    public String getDescription() {
        return description;
    }

    /**
     * Indica si es la opcion recomendada.
     * @return true si es recomendado
     */
    public boolean isRecommended() {
        return recommended;
    }

    /**
     * Representacion legible usada por los controles de seleccion.
     * @return nombre, tamano y marca de recomendado
     */
    @Override
    public String toString() {
        // Incluimos tamano y marca para que el menu sea autoexplicativo
        return displayName + "  ·  " + sizeLabel + (recommended ? "  ·  Recommended" : "");
    }
}
