package com.mangatl.models;

/**
 * Layer representa una capa sencilla de la pagina editable:
 * original bloqueada, limpieza/reconstruccion, texto traducido y elementos manuales.
 */
public class Layer {

    // Tipos de capa soportados por el renderer unificado
    public enum Type {
        ORIGINAL,
        CLEANING,
        TEXT,
        MANUAL
    }

    // Identificador estable de la capa
    private String id;
    // Nombre visible de la capa
    private String name;
    // Tipo funcional de la capa
    private Type type;
    // Visibilidad y bloqueo
    private boolean visible;
    private boolean locked;
    // Orden de dibujo ascendente (menor primero)
    private int order;

    /**
     * Crea una capa vacia de tipo ORIGINAL.
     */
    public Layer() {
        this(null, "Original", Type.ORIGINAL, 0, true, true);
    }

    /**
     * Crea una capa con todas sus propiedades.
     * @param id identificador de capa
     * @param name nombre visible
     * @param type tipo de capa
     * @param order orden de dibujo
     * @param visible visibilidad inicial
     * @param locked bloqueo inicial
     */
    public Layer(String id, String name, Type type, int order, boolean visible, boolean locked) {
        this.id = id;
        this.name = name;
        this.type = type != null ? type : Type.ORIGINAL;
        this.order = order;
        this.visible = visible;
        this.locked = locked;
    }

    /**
     * Devuelve el id de la capa.
     * @return id
     */
    public String getId() {
        return id;
    }

    /**
     * Establece el id de la capa.
     * @param id nuevo id
     */
    public void setId(String id) {
        this.id = id;
    }

    /**
     * Devuelve el nombre visible de la capa.
     * @return nombre
     */
    public String getName() {
        return name;
    }

    /**
     * Establece el nombre visible de la capa.
     * @param name nuevo nombre
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * Devuelve el tipo de capa.
     * @return tipo
     */
    public Type getType() {
        return type;
    }

    /**
     * Establece el tipo de capa.
     * @param type nuevo tipo
     */
    public void setType(Type type) {
        this.type = type != null ? type : Type.ORIGINAL;
    }

    /**
     * Indica si la capa es visible.
     * @return true si es visible
     */
    public boolean isVisible() {
        return visible;
    }

    /**
     * Establece la visibilidad de la capa.
     * @param visible true para mostrar
     */
    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /**
     * Indica si la capa esta bloqueada.
     * @return true si esta bloqueada
     */
    public boolean isLocked() {
        return locked;
    }

    /**
     * Establece el bloqueo de la capa.
     * @param locked true para bloquear
     */
    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    /**
     * Devuelve el orden de dibujo.
     * @return orden ascendente
     */
    public int getOrder() {
        return order;
    }

    /**
     * Establece el orden de dibujo.
     * @param order nuevo orden
     */
    public void setOrder(int order) {
        this.order = order;
    }

    /**
     * Crea una copia independiente de la capa.
     * @return copia de Layer
     */
    public Layer copy() {
        return new Layer(id, name, type, order, visible, locked);
    }

    /**
     * Crea el conjunto por defecto de capas de una pagina nueva.
     * @return lista mutable con las cuatro capas base
     */
    public static java.util.List<Layer> defaultLayers() {
        // Definimos las capas minimas del documento en orden de dibujo
        java.util.List<Layer> layers = new java.util.ArrayList<>();
        layers.add(new Layer("layer-original", "Original", Type.ORIGINAL, 0, true, true));
        layers.add(new Layer("layer-cleaning", "Cleaning", Type.CLEANING, 1, true, false));
        layers.add(new Layer("layer-text", "Translated text", Type.TEXT, 2, true, false));
        layers.add(new Layer("layer-manual", "Manual elements", Type.MANUAL, 3, true, false));
        return layers;
    }
}
