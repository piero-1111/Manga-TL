package com.mangatl.models;

import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;

import java.util.ArrayList;
import java.util.List;

/**
 * ProcessingSession agrupa las paginas de un documento junto con los
 * proveedores y los idiomas seleccionados para el flujo de traduccion.
 */
public class ProcessingSession {

    // Paginas cargadas en la sesion actual
    private final List<Page> pages;
    // Estado global de la sesion
    private PageState state;
    // Proveedor de OCR activo
    private OcrProvider ocrProvider;
    // Proveedor de traduccion activo
    private TranslationProvider translationProvider;
    // Idioma origen seleccionado ("ja" o "ko")
    private String sourceLanguage;
    // Idioma destino seleccionado ("es" o "en")
    private String targetLanguage;

    /**
     * Crea una sesion vacia con los valores por defecto.
     */
    public ProcessingSession() {
        // Inicializamos colecciones y valores por defecto
        this.pages = new ArrayList<>();
        this.state = PageState.PENDING;
        this.sourceLanguage = "ja";
        this.targetLanguage = "es";
    }

    /**
     * Crea una sesion completa con paginas, proveedores e idiomas.
     * @param pages paginas del documento
     * @param ocrProvider proveedor de OCR
     * @param translationProvider proveedor de traduccion
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     */
    public ProcessingSession(List<Page> pages, OcrProvider ocrProvider,
                             TranslationProvider translationProvider,
                             String sourceLanguage, String targetLanguage) {
        // Inicializamos la sesion y aplicamos los valores recibidos
        this();
        if (pages != null) {
            this.pages.addAll(pages);
        }
        this.ocrProvider = ocrProvider;
        this.translationProvider = translationProvider;
        this.sourceLanguage = sourceLanguage;
        this.targetLanguage = targetLanguage;
    }

    /**
     * Devuelve las paginas de la sesion.
     * @return lista de Page
     */
    public List<Page> getPages() {
        // Devolvemos la lista de paginas cargadas
        return pages;
    }

    /**
     * Anade una pagina a la sesion.
     * @param page pagina a agregar
     */
    public void addPage(Page page) {
        // Agregamos la pagina solo si no es nula
        if (page != null) {
            this.pages.add(page);
        }
    }

    /**
     * Devuelve el estado global de la sesion.
     * @return estado PageState
     */
    public PageState getState() {
        // Devolvemos el estado global actual
        return state;
    }

    /**
     * Establece el estado global de la sesion.
     * @param state nuevo estado
     */
    public void setState(PageState state) {
        // Guardamos el estado global
        this.state = state;
    }

    /**
     * Devuelve el proveedor de OCR activo.
     * @return OcrProvider activo
     */
    public OcrProvider getOcrProvider() {
        // Devolvemos el proveedor de OCR configurado
        return ocrProvider;
    }

    /**
     * Establece el proveedor de OCR activo.
     * @param ocrProvider nuevo proveedor de OCR
     */
    public void setOcrProvider(OcrProvider ocrProvider) {
        // Actualizamos el proveedor de OCR
        this.ocrProvider = ocrProvider;
    }

    /**
     * Devuelve el proveedor de traduccion activo.
     * @return TranslationProvider activo
     */
    public TranslationProvider getTranslationProvider() {
        // Devolvemos el proveedor de traduccion configurado
        return translationProvider;
    }

    /**
     * Establece el proveedor de traduccion activo.
     * @param translationProvider nuevo proveedor de traduccion
     */
    public void setTranslationProvider(TranslationProvider translationProvider) {
        // Actualizamos el proveedor de traduccion
        this.translationProvider = translationProvider;
    }

    /**
     * Devuelve el idioma origen de la sesion.
     * @return codigo de idioma origen
     */
    public String getSourceLanguage() {
        // Devolvemos el idioma origen seleccionado
        return sourceLanguage;
    }

    /**
     * Establece el idioma origen de la sesion.
     * @param sourceLanguage codigo de idioma origen ("ja" o "ko")
     */
    public void setSourceLanguage(String sourceLanguage) {
        // Actualizamos el idioma origen
        this.sourceLanguage = sourceLanguage;
    }

    /**
     * Devuelve el idioma destino de la sesion.
     * @return codigo de idioma destino
     */
    public String getTargetLanguage() {
        // Devolvemos el idioma destino seleccionado
        return targetLanguage;
    }

    /**
     * Establece el idioma destino de la sesion.
     * @param targetLanguage codigo de idioma destino ("es" o "en")
     */
    public void setTargetLanguage(String targetLanguage) {
        // Actualizamos el idioma destino
        this.targetLanguage = targetLanguage;
    }
}
