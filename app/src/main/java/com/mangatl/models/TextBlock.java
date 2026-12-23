package com.mangatl.models;

/**
 * TextBlock representa un elemento de texto editable de la pagina.
 * No es sinonimo de globo fisico: puede ser dialogo, narracion, pensamiento,
 * efecto sonoro o texto ambiental, con estado y estilo propios.
 */
public class TextBlock {

    // ID estable del bloque dentro de la pagina
    private String id;
    // Texto original detectado por OCR y traduccion asociada
    private String originalText;
    private String translatedText;
    // Idiomas de origen y destino del bloque
    private String sourceLanguage;
    private String targetLanguage;
    // Geometria rectangular en pixeles de imagen original
    private Region region;
    // Clasificacion opcional; "unknown" cuando el proveedor no la informa
    private String type;
    // Estado editorial del bloque
    private String state;
    // Indicadores de procedencia manual y edicion del usuario
    private boolean manual;
    private boolean editedByUser;
    // Referencia opcional a la region de origen
    private String sourceRegionId;
    // Estilo tipografico, visibilidad y bloqueo
    private TextStyle style;
    private boolean visible;
    private boolean locked;
    // Metadatos de procedencia OCR/traduccion
    private ProcessingMetadata metadata;

    /**
     * Crea un bloque vacio con valores seguros.
     */
    public TextBlock() {
        // Inicializamos un bloque visible con posicion valida minima
        this.id = null;
        this.originalText = "";
        this.translatedText = "";
        this.sourceLanguage = "ja";
        this.targetLanguage = "es";
        this.region = new Region();
        this.type = "unknown";
        this.state = "DETECTED";
        this.manual = false;
        this.editedByUser = false;
        this.sourceRegionId = null;
        this.style = new TextStyle();
        this.visible = true;
        this.locked = false;
        this.metadata = new ProcessingMetadata();
    }

    /**
     * Devuelve el identificador estable del bloque.
     * @return id
     */
    public String getId() {
        return id;
    }

    /**
     * Establece el identificador estable del bloque.
     * @param id nuevo id
     */
    public void setId(String id) {
        this.id = id;
    }

    /**
     * Devuelve el texto original.
     * @return texto OCR
     */
    public String getOriginalText() {
        return originalText;
    }

    /**
     * Establece el texto original.
     * @param originalText texto OCR
     */
    public void setOriginalText(String originalText) {
        this.originalText = originalText;
    }

    /**
     * Devuelve el texto traducido.
     * @return traduccion
     */
    public String getTranslatedText() {
        return translatedText;
    }

    /**
     * Establece el texto traducido.
     * @param translatedText traduccion
     */
    public void setTranslatedText(String translatedText) {
        this.translatedText = translatedText;
    }

    /**
     * Devuelve el idioma origen.
     * @return codigo de idioma
     */
    public String getSourceLanguage() {
        return sourceLanguage;
    }

    /**
     * Establece el idioma origen.
     * @param sourceLanguage codigo de idioma
     */
    public void setSourceLanguage(String sourceLanguage) {
        this.sourceLanguage = sourceLanguage == null || sourceLanguage.trim().isEmpty()
                ? "ja" : sourceLanguage.trim().toLowerCase();
    }

    /**
     * Devuelve el idioma destino.
     * @return codigo de idioma
     */
    public String getTargetLanguage() {
        return targetLanguage;
    }

    /**
     * Establece el idioma destino.
     * @param targetLanguage codigo de idioma
     */
    public void setTargetLanguage(String targetLanguage) {
        this.targetLanguage = targetLanguage == null || targetLanguage.trim().isEmpty()
                ? "es" : targetLanguage.trim().toLowerCase();
    }

    /**
     * Devuelve la region geometrica del bloque.
     * @return Region
     */
    public Region getRegion() {
        return region;
    }

    /**
     * Establece la region geometrica del bloque.
     * @param region nueva region (si es null se crea una por defecto)
     */
    public void setRegion(Region region) {
        this.region = region != null ? region : new Region();
    }

    /**
     * Devuelve el tipo/clasificacion del bloque.
     * @return tipo o "unknown"
     */
    public String getType() {
        return type;
    }

    /**
     * Establece el tipo/clasificacion del bloque.
     * @param type tipo textual o "unknown"
     */
    public void setType(String type) {
        this.type = type == null || type.trim().isEmpty() ? "unknown" : type.trim();
    }

    /**
     * Devuelve el estado editorial.
     * @return estado
     */
    public String getState() {
        return state;
    }

    /**
     * Establece el estado editorial.
     * @param state estado textual
     */
    public void setState(String state) {
        this.state = state == null || state.trim().isEmpty() ? "DETECTED" : state.trim();
    }

    /**
     * Indica si el bloque fue creado manualmente.
     * @return true si es manual
     */
    public boolean isManual() {
        return manual;
    }

    /**
     * Establece si el bloque es manual.
     * @param manual true para manual
     */
    public void setManual(boolean manual) {
        this.manual = manual;
    }

    /**
     * Indica si la traduccion fue editada por el usuario.
     * @return true si fue editada
     */
    public boolean isEditedByUser() {
        return editedByUser;
    }

    /**
     * Establece si la traduccion fue editada por el usuario.
     * @param editedByUser true si fue editada
     */
    public void setEditedByUser(boolean editedByUser) {
        this.editedByUser = editedByUser;
    }

    /**
     * Devuelve el id de la region de origen relacionada.
     * @return id de region o null
     */
    public String getSourceRegionId() {
        return sourceRegionId;
    }

    /**
     * Establece el id de la region de origen.
     * @param sourceRegionId id de region
     */
    public void setSourceRegionId(String sourceRegionId) {
        this.sourceRegionId = sourceRegionId;
    }

    /**
     * Devuelve el estilo tipografico.
     * @return TextStyle
     */
    public TextStyle getStyle() {
        return style;
    }

    /**
     * Establece el estilo tipografico.
     * @param style nuevo estilo (null usa valores por defecto)
     */
    public void setStyle(TextStyle style) {
        this.style = style != null ? style : new TextStyle();
    }

    /**
     * Indica si el bloque esta visible.
     * @return true si es visible
     */
    public boolean isVisible() {
        return visible;
    }

    /**
     * Establece la visibilidad del bloque.
     * @param visible true para mostrar
     */
    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /**
     * Indica si el bloque esta bloqueado.
     * @return true si esta bloqueado
     */
    public boolean isLocked() {
        return locked;
    }

    /**
     * Establece el bloqueo del bloque.
     * @param locked true para bloquear
     */
    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    /**
     * Devuelve los metadatos de procesamiento.
     * @return ProcessingMetadata
     */
    public ProcessingMetadata getMetadata() {
        return metadata;
    }

    /**
     * Establece los metadatos de procesamiento.
     * @param metadata nuevos metadatos
     */
    public void setMetadata(ProcessingMetadata metadata) {
        this.metadata = metadata != null ? metadata : new ProcessingMetadata();
    }

    /**
     * Crea una copia independiente del bloque.
     * @return copia de TextBlock
     */
    public TextBlock copy() {
        // Duplicamos todos los campos y objetos mutables anidados
        TextBlock copy = new TextBlock();
        copy.id = id;
        copy.originalText = originalText;
        copy.translatedText = translatedText;
        copy.sourceLanguage = sourceLanguage;
        copy.targetLanguage = targetLanguage;
        copy.region = region != null ? region.copy() : new Region();
        copy.type = type;
        copy.state = state;
        copy.manual = manual;
        copy.editedByUser = editedByUser;
        copy.sourceRegionId = sourceRegionId;
        copy.style = style != null ? style.copy() : new TextStyle();
        copy.visible = visible;
        copy.locked = locked;
        copy.metadata = metadata != null ? metadata.copy() : new ProcessingMetadata();
        return copy;
    }
}
