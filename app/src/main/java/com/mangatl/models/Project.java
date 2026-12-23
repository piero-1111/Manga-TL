package com.mangatl.models;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Project representa un proyecto de traduccion guardable: agrupa las paginas
 * del documento, los idiomas elegidos y los metadatos necesarios para
 * reanudar el trabajo mas tarde.
 */
public class Project {

    // Version actual del esquema de proyecto (v2 incluye documentos editables)
    public static final int CURRENT_SCHEMA_VERSION = 2;
    // Identificador unico del proyecto (tambien nombre de su carpeta)
    private String id;
    // Version del esquema para migraciones deterministas
    private int schemaVersion;
    // Glosario del proyecto (termino original -> traduccion preferida)
    private final java.util.Map<String, String> glossary;
    // Nombre visible del proyecto (por defecto el del archivo fuente)
    private String name;
    // Nombre original del archivo cargado (imagen, PDF o CBZ)
    private String sourceFileName;
    // Ruta original del archivo (informativa; las imagenes se guardan en el proyecto)
    private String sourcePath;
    // Idioma origen seleccionado ("ja" o "ko")
    private String sourceLanguage;
    // Idioma destino seleccionado ("es" o "en")
    private String targetLanguage;
    // Fecha de creacion en milisegundos
    private long createdAt;
    // Fecha de la ultima actualizacion en milisegundos
    private long updatedAt;
    // Ultima pagina mostrada por el usuario
    private int currentPageIndex;
    // Paginas que componen el proyecto
    private final List<Page> pages;

    /**
     * Crea un proyecto vacio con identificador y fechas nuevas.
     */
    public Project() {
        // Generamos identidad y marcas de tiempo iniciales
        this.id = UUID.randomUUID().toString();
        this.schemaVersion = CURRENT_SCHEMA_VERSION;
        this.glossary = new java.util.LinkedHashMap<>();
        this.name = "Untitled project";
        this.sourceFileName = "";
        this.sourcePath = "";
        this.sourceLanguage = "ja";
        this.targetLanguage = "es";
        this.createdAt = System.currentTimeMillis();
        this.updatedAt = this.createdAt;
        this.currentPageIndex = 0;
        this.pages = new ArrayList<>();
    }

    /**
     * Crea un proyecto con sus datos principales y sus paginas.
     * @param name nombre visible del proyecto
     * @param sourceFileName nombre del archivo fuente
     * @param sourcePath ruta original del archivo fuente (puede ser null)
     * @param pages paginas cargadas del documento
     */
    public Project(String name, String sourceFileName, String sourcePath, List<Page> pages) {
        // Reutilizamos el constructor base para inicializar id y fechas
        this();
        this.name = name != null && !name.trim().isEmpty() ? name.trim() : "Untitled project";
        this.sourceFileName = sourceFileName != null ? sourceFileName : "";
        this.sourcePath = sourcePath != null ? sourcePath : "";
        if (pages != null) {
            this.pages.addAll(pages);
        }
    }

    /**
     * Devuelve el identificador unico del proyecto.
     * @return id del proyecto
     */
    public String getId() {
        // Se usa para localizar la carpeta del proyecto en disco
        return id;
    }

    /**
     * Establece el identificador unico del proyecto.
     * @param id identificador a asignar
     */
    public void setId(String id) {
        // Si llega nulo generamos uno nuevo para no perder la identidad
        this.id = id == null || id.trim().isEmpty() ? UUID.randomUUID().toString() : id.trim();
    }

    /**
     * Devuelve el nombre visible del proyecto.
     * @return nombre del proyecto
     */
    public String getName() {
        // Mostrado en la lista de proyectos recientes y en el editor
        return name;
    }

    /**
     * Establece el nombre visible del proyecto.
     * @param name nuevo nombre
     */
    public void setName(String name) {
        // Mantenemos siempre un nombre legible
        this.name = name == null || name.trim().isEmpty() ? "Untitled project" : name.trim();
    }

    /**
     * Devuelve el nombre del archivo fuente original.
     * @return nombre del archivo
     */
    public String getSourceFileName() {
        // Util para mostrar el origen del proyecto
        return sourceFileName;
    }

    /**
     * Establece el nombre del archivo fuente.
     * @param sourceFileName nombre del archivo
     */
    public void setSourceFileName(String sourceFileName) {
        // Guardamos cadena vacia si no se conoce el nombre
        this.sourceFileName = sourceFileName != null ? sourceFileName : "";
    }

    /**
     * Devuelve la ruta original del archivo fuente.
     * @return ruta informativa del archivo
     */
    public String getSourcePath() {
        // Puede estar vacia en proyectos antiguos o movidos
        return sourcePath;
    }

    /**
     * Establece la ruta original del archivo fuente.
     * @param sourcePath ruta del archivo
     */
    public void setSourcePath(String sourcePath) {
        // Guardamos cadena vacia si la ruta es nula
        this.sourcePath = sourcePath != null ? sourcePath : "";
    }

    /**
     * Devuelve el idioma origen del proyecto.
     * @return codigo de idioma ("ja" o "ko")
     */
    public String getSourceLanguage() {
        // Idioma usado por el OCR
        return sourceLanguage;
    }

    /**
     * Establece el idioma origen del proyecto.
     * @param sourceLanguage codigo de idioma ("ja" o "ko")
     */
    public void setSourceLanguage(String sourceLanguage) {
        // Normalizamos a minusculas y usamos japones por defecto
        this.sourceLanguage = sourceLanguage == null || sourceLanguage.trim().isEmpty()
                ? "ja" : sourceLanguage.trim().toLowerCase();
    }

    /**
     * Devuelve el idioma destino del proyecto.
     * @return codigo de idioma ("es" o "en")
     */
    public String getTargetLanguage() {
        // Idioma al que se traducen los globos
        return targetLanguage;
    }

    /**
     * Establece el idioma destino del proyecto.
     * @param targetLanguage codigo de idioma ("es" o "en")
     */
    public void setTargetLanguage(String targetLanguage) {
        // Normalizamos a minusculas y usamos espanol por defecto
        this.targetLanguage = targetLanguage == null || targetLanguage.trim().isEmpty()
                ? "es" : targetLanguage.trim().toLowerCase();
    }

    /**
     * Devuelve la fecha de creacion del proyecto.
     * @return epoch en milisegundos
     */
    public long getCreatedAt() {
        // Se conserva al actualizar el proyecto
        return createdAt;
    }

    /**
     * Establece la fecha de creacion del proyecto.
     * @param createdAt epoch en milisegundos
     */
    public void setCreatedAt(long createdAt) {
        // Permite restaurar la fecha al cargar desde disco
        this.createdAt = createdAt;
    }

    /**
     * Devuelve la fecha de la ultima actualizacion.
     * @return epoch en milisegundos
     */
    public long getUpdatedAt() {
        // Se usa para ordenar proyectos recientes
        return updatedAt;
    }

    /**
     * Establece la fecha de la ultima actualizacion.
     * @param updatedAt epoch en milisegundos
     */
    public void setUpdatedAt(long updatedAt) {
        // El almacen actualiza esta marca al guardar
        this.updatedAt = updatedAt;
    }

    /**
     * Devuelve el indice de la ultima pagina mostrada.
     * @return indice 0-based de la pagina actual
     */
    public int getCurrentPageIndex() {
        // Permite reanudar el proyecto en la misma pagina
        return currentPageIndex;
    }

    /**
     * Establece el indice de la pagina actual.
     * @param currentPageIndex indice 0-based
     */
    public void setCurrentPageIndex(int currentPageIndex) {
        // Evitamos indices negativos
        this.currentPageIndex = Math.max(0, currentPageIndex);
    }

    /**
     * Devuelve la lista mutable de paginas del proyecto.
     * @return lista de Page
     */
    public List<Page> getPages() {
        // La UI y los servicios trabajan sobre esta lista
        return pages;
    }

    /**
     * Devuelve la version del esquema del proyecto.
     * @return version de esquema
     */
    public int getSchemaVersion() {
        return schemaVersion;
    }

    /**
     * Establece la version del esquema del proyecto.
     * @param schemaVersion version positiva
     */
    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = Math.max(1, schemaVersion);
    }

    /**
     * Devuelve una copia inmutable del glosario del proyecto.
     * @return mapa termino original -> traduccion preferida
     */
    public java.util.Map<String, String> getGlossary() {
        return java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(glossary));
    }

    /**
     * Reemplaza el glosario del proyecto.
     * @param entries terminos y traducciones preferidas (puede ser null)
     */
    public void setGlossary(java.util.Map<String, String> entries) {
        this.glossary.clear();
        if (entries != null) {
            for (java.util.Map.Entry<String, String> entry : entries.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().trim().isEmpty()) {
                    this.glossary.put(entry.getKey().trim(),
                            entry.getValue() == null ? "" : entry.getValue().trim());
                }
            }
        }
    }

    /**
     * Anade o actualiza una entrada del glosario.
     * @param original termino original
     * @param translation traduccion preferida
     */
    public void putGlossaryEntry(String original, String translation) {
        if (original != null && !original.trim().isEmpty()) {
            this.glossary.put(original.trim(), translation == null ? "" : translation.trim());
        }
    }
}
