package com.mangatl.models;

/**
 * ProjectSummary es una vista ligera de un proyecto guardado que se muestra
 * en la lista de proyectos recientes sin cargar las imagenes en memoria.
 */
public class ProjectSummary {

    // Identificador del proyecto
    private final String id;
    // Nombre visible del proyecto
    private final String name;
    // Nombre del archivo fuente original
    private final String sourceFileName;
    // Numero total de paginas
    private final int pageCount;
    // Numero de paginas con al menos un globo traducido
    private final int translatedPages;
    // Idioma origen del proyecto
    private final String sourceLanguage;
    // Idioma destino del proyecto
    private final String targetLanguage;
    // Fecha de la ultima actualizacion
    private final long updatedAt;

    /**
     * Crea un resumen de proyecto para la pantalla principal.
     * @param id identificador del proyecto
     * @param name nombre visible
     * @param sourceFileName nombre del archivo fuente
     * @param pageCount total de paginas
     * @param translatedPages paginas ya traducidas
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param updatedAt fecha de actualizacion
     */
    public ProjectSummary(String id, String name, String sourceFileName, int pageCount,
                          int translatedPages, String sourceLanguage, String targetLanguage,
                          long updatedAt) {
        // Guardamos todos los datos necesarios para la tarjeta del proyecto
        this.id = id;
        this.name = name != null && !name.trim().isEmpty() ? name : "Untitled project";
        this.sourceFileName = sourceFileName != null ? sourceFileName : "";
        this.pageCount = pageCount;
        this.translatedPages = translatedPages;
        this.sourceLanguage = sourceLanguage != null ? sourceLanguage : "ja";
        this.targetLanguage = targetLanguage != null ? targetLanguage : "es";
        this.updatedAt = updatedAt;
    }

    /**
     * Devuelve el identificador del proyecto.
     * @return id del proyecto
     */
    public String getId() {
        // Usado para abrir el proyecto al pulsar Resume
        return id;
    }

    /**
     * Devuelve el nombre visible del proyecto.
     * @return nombre del proyecto
     */
    public String getName() {
        // Titulo principal de la tarjeta
        return name;
    }

    /**
     * Devuelve el nombre del archivo fuente original.
     * @return nombre del archivo
     */
    public String getSourceFileName() {
        // Detalle secundario de la tarjeta
        return sourceFileName;
    }

    /**
     * Devuelve el numero total de paginas.
     * @return total de paginas
     */
    public int getPageCount() {
        // Se usa para el texto de progreso
        return pageCount;
    }

    /**
     * Devuelve el numero de paginas ya traducidas.
     * @return paginas con traducciones
     */
    public int getTranslatedPages() {
        // Se usa para el texto de progreso
        return translatedPages;
    }

    /**
     * Devuelve el idioma origen del proyecto.
     * @return codigo de idioma
     */
    public String getSourceLanguage() {
        // Mostrado como par de idiomas
        return sourceLanguage;
    }

    /**
     * Devuelve el idioma destino del proyecto.
     * @return codigo de idioma
     */
    public String getTargetLanguage() {
        // Mostrado como par de idiomas
        return targetLanguage;
    }

    /**
     * Devuelve la fecha de ultima actualizacion.
     * @return epoch en milisegundos
     */
    public long getUpdatedAt() {
        // Permite ordenar y mostrar "hace X minutos"
        return updatedAt;
    }
}
