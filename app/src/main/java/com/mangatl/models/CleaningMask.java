package com.mangatl.models;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CleaningMask representa una mascara de limpieza independiente del bloque de texto.
 * Puede ser automatica o manual y guarda la geometria y parametros para regenerar
 * el inpainting de forma no destructiva.
 */
public class CleaningMask {

    // Identificador unico de la mascara
    private String id;
    // Geometria de la mascara (rectangulo o poligono) en pixeles de imagen original
    private Region region;
    // Tipo de mascara (rect, polygon, legacy)
    private String type;
    // Estado de aplicacion (PENDING, APPLIED, IGNORED)
    private String state;
    // Origen de la mascara: AUTO o MANUAL
    private String origin;
    // Bloque o region relacionada opcional
    private String relatedBlockId;
    // Parametros usados al generar la limpieza (radios, padding, proveedor, etc.)
    private final Map<String, String> parameters;

    /**
     * Crea una mascara vacia con valores seguros.
     */
    public CleaningMask() {
        this.id = null;
        this.region = new Region();
        this.type = "rect";
        this.state = "PENDING";
        this.origin = "AUTO";
        this.relatedBlockId = null;
        this.parameters = new LinkedHashMap<>();
    }

    /**
     * Crea una mascara rectangular con identidad, geometria y origen.
     * @param id identificador de la mascara
     * @param region geometria en pixeles de imagen original
     * @param origin AUTO o MANUAL
     */
    public CleaningMask(String id, Region region, String origin) {
        // Delegamos en el constructor base para inicializar parametros
        this();
        this.id = id;
        this.region = region != null ? region.copy() : new Region();
        this.origin = origin == null || origin.trim().isEmpty() ? "AUTO" : origin.trim().toUpperCase();
    }

    /**
     * Devuelve el id de la mascara.
     * @return id
     */
    public String getId() {
        return id;
    }

    /**
     * Establece el id de la mascara.
     * @param id nuevo id
     */
    public void setId(String id) {
        this.id = id;
    }

    /**
     * Devuelve la geometria de la mascara.
     * @return Region
     */
    public Region getRegion() {
        return region;
    }

    /**
     * Establece la geometria de la mascara.
     * @param region nueva region
     */
    public void setRegion(Region region) {
        this.region = region != null ? region : new Region();
    }

    /**
     * Devuelve el tipo de mascara.
     * @return tipo
     */
    public String getType() {
        return type;
    }

    /**
     * Establece el tipo de mascara.
     * @param type tipo textual (rect, polygon, legacy)
     */
    public void setType(String type) {
        this.type = type == null || type.trim().isEmpty() ? "rect" : type.trim();
    }

    /**
     * Devuelve el estado de la mascara.
     * @return estado
     */
    public String getState() {
        return state;
    }

    /**
     * Establece el estado de la mascara.
     * @param state estado textual
     */
    public void setState(String state) {
        this.state = state == null || state.trim().isEmpty() ? "PENDING" : state.trim();
    }

    /**
     * Devuelve el origen de la mascara.
     * @return AUTO o MANUAL
     */
    public String getOrigin() {
        return origin;
    }

    /**
     * Establece el origen de la mascara.
     * @param origin AUTO o MANUAL
     */
    public void setOrigin(String origin) {
        this.origin = origin == null || origin.trim().isEmpty() ? "AUTO" : origin.trim().toUpperCase();
    }

    /**
     * Devuelve el bloque relacionado opcional.
     * @return id de bloque o null
     */
    public String getRelatedBlockId() {
        return relatedBlockId;
    }

    /**
     * Establece el bloque relacionado.
     * @param relatedBlockId id de bloque o null
     */
    public void setRelatedBlockId(String relatedBlockId) {
        this.relatedBlockId = relatedBlockId;
    }

    /**
     * Devuelve una copia inmutable de los parametros de la mascara.
     * @return mapa de parametros
     */
    public Map<String, String> getParameters() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    /**
     * Reemplaza los parametros de la mascara.
     * @param params mapa de parametros (puede ser null)
     */
    public void setParameters(Map<String, String> params) {
        // Limpiamos y copiamos solo entradas con clave
        this.parameters.clear();
        if (params != null) {
            for (Map.Entry<String, String> entry : params.entrySet()) {
                if (entry.getKey() != null) {
                    this.parameters.put(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
                }
            }
        }
    }

    /**
     * Anade un parametro de generacion de limpieza.
     * @param key clave del parametro
     * @param value valor textual
     */
    public void putParameter(String key, String value) {
        if (key != null) {
            this.parameters.put(key, value == null ? "" : value);
        }
    }

    /**
     * Crea una copia independiente de la mascara.
     * @return copia de CleaningMask
     */
    public CleaningMask copy() {
        // Duplicamos region, metadatos y parametros
        CleaningMask copy = new CleaningMask(id, region, origin);
        copy.type = type;
        copy.state = state;
        copy.relatedBlockId = relatedBlockId;
        copy.parameters.putAll(parameters);
        return copy;
    }
}
