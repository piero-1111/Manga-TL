package com.mangatl.models;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Page representa una pagina de manga/manhwa dentro de una sesion de procesamiento.
 * Contiene la imagen original, la imagen limpia tras el inpainting, los globos
 * detectados/traducidos y el estado actual de la pagina.
 */
public class Page {

    // Posicion de la pagina dentro del documento (0-based)
    private final int index;
    // Imagen original extraida del archivo de entrada
    private final BufferedImage originalImage;
    // Imagen tras borrar el texto original (null hasta procesar)
    private BufferedImage cleanedImage;
    // Lista de globos detectados y traducidos en esta pagina
    private final List<Bubble> bubbles;
    // Estado actual de la pagina en el flujo de trabajo
    private PageState state;
    // Documento editable asociado a la pagina (bloques, regiones, capas, mascaras)
    private PageDocument document;
    // Metadatos de procedencia de la ultima etapa de procesamiento
    private ProcessingMetadata metadata;

    /**
     * Crea una pagina pendiente con su imagen original.
     * @param index posicion de la pagina en el documento
     * @param originalImage imagen original de la pagina
     */
    public Page(int index, BufferedImage originalImage) {
        // Guardamos indice e imagen original
        this.index = index;
        this.originalImage = originalImage;
        // Inicializamos los campos derivados
        this.cleanedImage = null;
        this.bubbles = new ArrayList<>();
        this.state = PageState.PENDING;
        // Creamos el documento editable vacio con capas base y referencia al original
        this.document = new PageDocument();
        this.document.setPageId("page-" + (index + 1));
        this.document.setOriginalImageReference(String.format("pages/page_%04d_original.png", index + 1));
        this.metadata = this.document.getProcessingMetadata();
    }

    /**
     * Crea una pagina ya procesada con su imagen limpia y sus globos.
     * @param index posicion de la pagina en el documento
     * @param originalImage imagen original de la pagina
     * @param cleanedImage imagen tras el inpainting
     * @param bubbles globos detectados y traducidos
     */
    public Page(int index, BufferedImage originalImage, BufferedImage cleanedImage, List<Bubble> bubbles) {
        // Reutilizamos el constructor base y completamos los datos procesados
        this(index, originalImage);
        this.cleanedImage = cleanedImage;
        if (bubbles != null) {
            this.bubbles.addAll(bubbles);
        }
        this.state = PageState.APPROVED;
    }

    /**
     * Devuelve la posicion de la pagina en el documento.
     * @return indice 0-based de la pagina
     */
    public int getIndex() {
        // Devolvemos el indice asignado al cargar la pagina
        return index;
    }

    /**
     * Devuelve la imagen original de la pagina.
     * @return BufferedImage original
     */
    public BufferedImage getOriginalImage() {
        // Devolvemos la imagen original sin modificar
        return originalImage;
    }

    /**
     * Devuelve la imagen limpia tras el inpainting.
     * @return imagen limpia o null si no se ha procesado
     */
    public BufferedImage getCleanedImage() {
        // Puede ser null mientras la pagina no se haya procesado
        return cleanedImage;
    }

    /**
     * Establece la imagen limpia tras el inpainting.
     * @param cleanedImage imagen resultante del inpainting
     */
    public void setCleanedImage(BufferedImage cleanedImage) {
        // Guardamos la nueva imagen limpia
        this.cleanedImage = cleanedImage;
    }

    /**
     * Devuelve la lista mutable de globos de la pagina.
     * @return lista de Bubble
     */
    public List<Bubble> getBubbles() {
        // Devolvemos la lista para que controladores y UI la consulten
        return bubbles;
    }

    /**
     * Reemplaza la lista de globos de la pagina.
     * @param newBubbles nuevos globos detectados/traducidos
     */
    public void setBubbles(List<Bubble> newBubbles) {
        // Limpiamos la lista actual para conservar la misma instancia
        this.bubbles.clear();
        if (newBubbles != null) {
            // Anadimos los nuevos globos
            this.bubbles.addAll(newBubbles);
        }
    }

    /**
     * Devuelve el estado actual de la pagina.
     * @return estado PageState
     */
    public PageState getState() {
        // Devolvemos el estado actual del flujo
        return state;
    }

    /**
     * Establece el estado actual de la pagina.
     * @param state nuevo estado
     */
    public void setState(PageState state) {
        // Guardamos el nuevo estado
        this.state = state;
    }

    /**
     * Devuelve la imagen a mostrar: la limpia si existe o la original en caso contrario.
     * @return imagen visible de la pagina
     */
    public BufferedImage getDisplayImage() {
        // Preferimos la version limpia tras inpainting cuando esta disponible
        return cleanedImage != null ? cleanedImage : originalImage;
    }

    /**
     * Devuelve el documento editable asociado a la pagina.
     * @return documento de pagina (nunca null)
     */
    public PageDocument getDocument() {
        if (document == null) {
            document = new PageDocument();
            document.setPageId("page-" + (index + 1));
        }
        return document;
    }

    /**
     * Establece el documento editable de la pagina.
     * @param document documento nuevo (null crea uno vacio)
     */
    public void setDocument(PageDocument document) {
        this.document = document != null ? document : new PageDocument();
        this.metadata = this.document.getProcessingMetadata();
    }

    /**
     * Asigna el documento sin sincronizar los globos (uso interno del adaptador).
     * @param document documento ya aplicado a la pagina
     */
    public void setDocumentWithoutSync(PageDocument document) {
        this.document = document != null ? document : new PageDocument();
        this.metadata = this.document.getProcessingMetadata();
    }

    /**
     * Sincroniza bloques y regiones del documento con los globos actuales.
     */
    public void syncDocumentToBubbles() {
        // Delegamos en el adaptador para mantener una unica conversion Bubble -> documento
        BubbleDocumentAdapter.syncDocument(getDocument(), index, bubbles, "ja", "es");
    }

    /**
     * Sincroniza bloques y regiones del documento usando los idiomas del proyecto.
     * @param sourceLanguage idioma origen del proyecto
     * @param targetLanguage idioma destino del proyecto
     */
    public void syncDocumentToBubbles(String sourceLanguage, String targetLanguage) {
        BubbleDocumentAdapter.syncDocument(getDocument(), index, bubbles,
                sourceLanguage, targetLanguage);
    }

    /**
     * Devuelve la copia actual del documento sincronizada con los globos.
     * @return documento sincronizado
     */
    public PageDocument getDocumentSnapshot() {
        // Sincronizamos sin modificar la imagen original
        syncDocumentToBubbles();
        return getDocument().copy();
    }

    /**
     * Devuelve las capas actuales de la pagina.
     * @return lista mutable de capas
     */
    public List<Layer> getLayers() {
        return getDocument().getLayers();
    }

    /**
     * Establece las capas de la pagina.
     * @param layers nuevas capas (null restaura las predeterminadas)
     */
    public void setLayers(List<Layer> layers) {
        getDocument().setLayers(layers);
    }

    /**
     * Devuelve las mascaras de limpieza de la pagina.
     * @return lista mutable de mascaras
     */
    public List<CleaningMask> getCleaningMasks() {
        return getDocument().getCleaningMasks();
    }

    /**
     * Establece las mascaras de limpieza de la pagina.
     * @param masks nuevas mascaras
     */
    public void setCleaningMasks(List<CleaningMask> masks) {
        getDocument().setCleaningMasks(masks);
    }

    /**
     * Devuelve los metadatos de procesamiento de la pagina.
     * @return metadatos
     */
    public ProcessingMetadata getMetadata() {
        if (metadata == null) {
            metadata = getDocument().getProcessingMetadata();
        }
        return metadata;
    }

    /**
     * Establece los metadatos de procesamiento.
     * @param metadata nuevos metadatos
     */
    public void setMetadata(ProcessingMetadata metadata) {
        this.metadata = metadata != null ? metadata : new ProcessingMetadata();
        getDocument().setProcessingMetadata(this.metadata);
    }
}
