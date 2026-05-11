package com.mangatl.models;

/**
 * Bubble representa un globo de diálogo detectado en una página de manga/manhwa.
 * Esta clase contiene las coordenadas del globo, el texto original detectado
 * por el OCR y la traducción resultante. Forma parte del modelo de datos
 * que se comparte entre OcrProvider, TranslationProvider y la UI.
 */
public class Bubble {
    // Identificador único del globo, usado para mapear traducciones y ediciones del usuario.
    private String id;
    // Coordenada X (pixel) del vértice superior izquierdo del globo en la imagen.
    private int x;
    // Coordenada Y (pixel) del vértice superior izquierdo del globo en la imagen.
    private int y;
    // Ancho del globo en píxeles.
    private int width;
    // Alto del globo en píxeles.
    private int height;
    // Texto original detectado por OCR (japonés o coreano).
    private String originalText;
    // Texto traducido; inicialmente puede ser null hasta que se traduzca.
    private String translatedText;
    // Marca si el usuario editó manualmente la traducción.
    private boolean editedByUser;

    /**
     * Constructor vacío para frameworks y serialización.
     */
    public Bubble() {
        // Inicializamos valores por defecto para evitar nulls inesperados.
        this.id = null;
        this.x = 0;
        this.y = 0;
        this.width = 0;
        this.height = 0;
        this.originalText = null;
        this.translatedText = null;
        this.editedByUser = false;
    }

    /**
     * Constructor completo con todos los parámetros del modelo Bubble.
     * @param id identificador único del globo
     * @param x coordenada X del globo
     * @param y coordenada Y del globo
     * @param width ancho del globo
     * @param height alto del globo
     * @param originalText texto original detectado por OCR
     * @param translatedText texto traducido (puede ser null)
     * @param editedByUser true si el usuario editó la traducción manualmente
     */
    public Bubble(String id, int x, int y, int width, int height, String originalText, String translatedText, boolean editedByUser) {
        // Asignamos cada atributo con los valores recibidos en el constructor.
        this.id = id;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.originalText = originalText;
        this.translatedText = translatedText;
        this.editedByUser = editedByUser;
    }

    /**
     * Devuelve el id del globo.
     * @return id del globo
     */
    public String getId() {
        // Retornamos el identificador único.
        return id;
    }

    /**
     * Establece el id del globo.
     * @param id identificador único a asignar
     */
    public void setId(String id) {
        // Guardamos el id recibido.
        this.id = id;
    }

    /**
     * Devuelve la coordenada X del globo.
     * @return coordenada X en píxeles
     */
    public int getX() {
        // Retornamos la coordenada X.
        return x;
    }

    /**
     * Establece la coordenada X del globo.
     * @param x coordenada X en píxeles
     */
    public void setX(int x) {
        // Guardamos la coordenada X recibida.
        this.x = x;
    }

    /**
     * Devuelve la coordenada Y del globo.
     * @return coordenada Y en píxeles
     */
    public int getY() {
        // Retornamos la coordenada Y.
        return y;
    }

    /**
     * Establece la coordenada Y del globo.
     * @param y coordenada Y en píxeles
     */
    public void setY(int y) {
        // Guardamos la coordenada Y recibida.
        this.y = y;
    }

    /**
     * Devuelve el ancho del globo.
     * @return ancho en píxeles
     */
    public int getWidth() {
        // Retornamos el ancho.
        return width;
    }

    /**
     * Establece el ancho del globo.
     * @param width ancho en píxeles
     */
    public void setWidth(int width) {
        // Guardamos el ancho recibido.
        this.width = width;
    }

    /**
     * Devuelve el alto del globo.
     * @return alto en píxeles
     */
    public int getHeight() {
        // Retornamos el alto.
        return height;
    }

    /**
     * Establece el alto del globo.
     * @param height alto en píxeles
     */
    public void setHeight(int height) {
        // Guardamos el alto recibido.
        this.height = height;
    }

    /**
     * Devuelve el texto original detectado por OCR.
     * @return texto original (japonés o coreano)
     */
    public String getOriginalText() {
        // Retornamos el texto original.
        return originalText;
    }

    /**
     * Establece el texto original detectado por OCR.
     * @param originalText texto original a asignar
     */
    public void setOriginalText(String originalText) {
        // Guardamos el texto original recibido.
        this.originalText = originalText;
    }

    /**
     * Devuelve el texto traducido.
     * @return texto traducido o null si no existe
     */
    public String getTranslatedText() {
        // Retornamos la traducción.
        return translatedText;
    }

    /**
     * Establece el texto traducido.
     * @param translatedText texto traducido a asignar
     */
    public void setTranslatedText(String translatedText) {
        // Guardamos la traducción recibida.
        this.translatedText = translatedText;
    }

    /**
     * Indica si el usuario editó manualmente la traducción.
     * @return true si fue editado por el usuario
     */
    public boolean isEditedByUser() {
        // Retornamos el flag de edición por usuario.
        return editedByUser;
    }

    /**
     * Establece el flag que indica si el usuario editó la traducción.
     * @param editedByUser true si fue editado por el usuario
     */
    public void setEditedByUser(boolean editedByUser) {
        // Guardamos el flag de edición.
        this.editedByUser = editedByUser;
    }

    /**
     * Representación en String del objeto Bubble para facilitar el debug.
     * @return String con los valores principales del modelo
     */
    @Override
    public String toString() {
        // Construimos una representación legible del objeto para logs y debugging.
        return "Bubble{" +
                "id='" + id + '\'' +
                ", x=" + x +
                ", y=" + y +
                ", width=" + width +
                ", height=" + height +
                ", originalText='" + originalText + '\'' +
                ", translatedText='" + translatedText + '\'' +
                ", editedByUser=" + editedByUser +
                '}';
    }
}

