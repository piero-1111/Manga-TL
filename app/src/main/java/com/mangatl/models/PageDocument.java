package com.mangatl.models;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * PageDocument representa el documento editable de una pagina: referencia a la
 * imagen original, capas, bloques de texto, regiones, mascaras de limpieza y
 * metadatos de procesamiento. No depende de JavaFX.
 */
public class PageDocument {

    // Version actual del esquema del documento de pagina
    public static final int SCHEMA_VERSION = 2;

    // Identidad del documento y de la pagina asociada
    private String id;
    private int schemaVersion;
    private String pageId;
    // Referencia textual a la imagen original dentro del proyecto
    private String originalImageReference;
    // Capas, bloques, regiones y mascaras
    private final List<Layer> layers;
    private final List<TextBlock> textBlocks;
    private final List<Region> regions;
    private final List<CleaningMask> cleaningMasks;
    // Metadatos de procesamiento y timestamps
    private ProcessingMetadata processingMetadata;
    private long createdAt;
    private long updatedAt;

    /**
     * Crea un documento de pagina nuevo con capas por defecto.
     */
    public PageDocument() {
        // Generamos identidad y fechas iniciales
        this.id = UUID.randomUUID().toString();
        this.schemaVersion = SCHEMA_VERSION;
        this.pageId = "";
        this.originalImageReference = "";
        this.layers = Layer.defaultLayers();
        this.textBlocks = new ArrayList<>();
        this.regions = new ArrayList<>();
        this.cleaningMasks = new ArrayList<>();
        this.processingMetadata = new ProcessingMetadata();
        this.createdAt = System.currentTimeMillis();
        this.updatedAt = this.createdAt;
    }

    /**
     * Devuelve el id del documento.
     * @return id
     */
    public String getId() {
        return id;
    }

    /**
     * Establece el id del documento.
     * @param id nuevo id
     */
    public void setId(String id) {
        this.id = id == null || id.trim().isEmpty() ? UUID.randomUUID().toString() : id.trim();
    }

    /**
     * Devuelve la version del esquema.
     * @return version
     */
    public int getSchemaVersion() {
        return schemaVersion;
    }

    /**
     * Establece la version del esquema.
     * @param schemaVersion version positiva
     */
    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = Math.max(1, schemaVersion);
    }

    /**
     * Devuelve el id de la pagina.
     * @return pageId
     */
    public String getPageId() {
        return pageId;
    }

    /**
     * Establece el id de la pagina.
     * @param pageId nuevo pageId
     */
    public void setPageId(String pageId) {
        this.pageId = pageId == null ? "" : pageId.trim();
    }

    /**
     * Devuelve la referencia a la imagen original.
     * @return referencia textual
     */
    public String getOriginalImageReference() {
        return originalImageReference;
    }

    /**
     * Establece la referencia a la imagen original.
     * @param originalImageReference nombre/referencia de recurso
     */
    public void setOriginalImageReference(String originalImageReference) {
        this.originalImageReference = originalImageReference == null ? "" : originalImageReference.trim();
    }

    /**
     * Devuelve la lista mutable de capas.
     * @return capas
     */
    public List<Layer> getLayers() {
        return layers;
    }

    /**
     * Reemplaza las capas del documento.
     * @param newLayers nuevas capas (null o vacia restaura las predeterminadas)
     */
    public void setLayers(List<Layer> newLayers) {
        this.layers.clear();
        if (newLayers == null || newLayers.isEmpty()) {
            this.layers.addAll(Layer.defaultLayers());
        } else {
            for (Layer layer : newLayers) {
                if (layer != null) {
                    this.layers.add(layer.copy());
                }
            }
        }
    }

    /**
     * Devuelve la lista mutable de bloques de texto.
     * @return bloques
     */
    public List<TextBlock> getTextBlocks() {
        return textBlocks;
    }

    /**
     * Devuelve la lista mutable de regiones.
     * @return regiones
     */
    public List<Region> getRegions() {
        return regions;
    }

    /**
     * Devuelve la lista mutable de mascaras de limpieza.
     * @return mascaras
     */
    public List<CleaningMask> getCleaningMasks() {
        return cleaningMasks;
    }

    /**
     * Reemplaza las mascaras de limpieza del documento.
     * @param masks nuevas mascaras
     */
    public void setCleaningMasks(List<CleaningMask> masks) {
        this.cleaningMasks.clear();
        if (masks != null) {
            for (CleaningMask mask : masks) {
                if (mask != null) {
                    this.cleaningMasks.add(mask.copy());
                }
            }
        }
    }

    /**
     * Devuelve los metadatos de procesamiento.
     * @return metadatos
     */
    public ProcessingMetadata getProcessingMetadata() {
        return processingMetadata;
    }

    /**
     * Establece los metadatos de procesamiento.
     * @param processingMetadata nuevos metadatos
     */
    public void setProcessingMetadata(ProcessingMetadata processingMetadata) {
        this.processingMetadata = processingMetadata != null ? processingMetadata : new ProcessingMetadata();
    }

    /**
     * Devuelve la fecha de creacion.
     * @return epoch en milisegundos
     */
    public long getCreatedAt() {
        return createdAt;
    }

    /**
     * Establece la fecha de creacion.
     * @param createdAt epoch en milisegundos
     */
    public void setCreatedAt(long createdAt) {
        this.createdAt = Math.max(0L, createdAt);
    }

    /**
     * Devuelve la fecha de actualizacion.
     * @return epoch en milisegundos
     */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Establece la fecha de actualizacion.
     * @param updatedAt epoch en milisegundos
     */
    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = Math.max(0L, updatedAt);
    }

    /**
     * Busca una capa por tipo.
     * @param type tipo de capa
     * @return primera capa del tipo o null
     */
    public Layer findLayer(Layer.Type type) {
        for (Layer layer : layers) {
            if (layer != null && layer.getType() == type) {
                return layer;
            }
        }
        return null;
    }

    /**
     * Indica si una capa de un tipo esta visible (true si no existe la capa).
     * @param type tipo de capa
     * @return true si debe renderizarse
     */
    public boolean isLayerVisible(Layer.Type type) {
        Layer layer = findLayer(type);
        return layer == null || layer.isVisible();
    }

    /**
     * Crea una copia profunda del documento.
     * @return copia de PageDocument
     */
    public PageDocument copy() {
        // Duplicamos listas y objetos mutables para permitir guardado en segundo plano
        PageDocument copy = new PageDocument();
        copy.id = id;
        copy.schemaVersion = schemaVersion;
        copy.pageId = pageId;
        copy.originalImageReference = originalImageReference;
        copy.layers.clear();
        for (Layer layer : layers) {
            copy.layers.add(layer.copy());
        }
        for (TextBlock block : textBlocks) {
            copy.textBlocks.add(block.copy());
        }
        for (Region region : regions) {
            copy.regions.add(region.copy());
        }
        for (CleaningMask mask : cleaningMasks) {
            copy.cleaningMasks.add(mask.copy());
        }
        copy.processingMetadata = processingMetadata.copy();
        copy.createdAt = createdAt;
        copy.updatedAt = updatedAt;
        return copy;
    }
}
