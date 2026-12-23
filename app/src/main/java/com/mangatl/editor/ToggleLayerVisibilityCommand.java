package com.mangatl.editor;

import com.mangatl.models.Layer;
import com.mangatl.models.PageDocument;

/**
 * ToggleLayerVisibilityCommand muestra u oculta una capa del documento.
 */
public class ToggleLayerVisibilityCommand implements EditorCommand {

    private final PageDocument document;
    private final Layer.Type type;
    private final boolean newVisible;
    private boolean oldVisible;

    /**
     * Crea el comando de visibilidad de capa.
     * @param document documento de pagina
     * @param type tipo de capa
     * @param newVisible nueva visibilidad
     */
    public ToggleLayerVisibilityCommand(PageDocument document, Layer.Type type, boolean newVisible) {
        this.document = document;
        this.type = type;
        this.newVisible = newVisible;
    }

    @Override
    public void execute() {
        Layer layer = document != null ? document.findLayer(type) : null;
        if (layer != null) {
            oldVisible = layer.isVisible();
            layer.setVisible(newVisible);
        }
    }

    @Override
    public void undo() {
        Layer layer = document != null ? document.findLayer(type) : null;
        if (layer != null) {
            layer.setVisible(oldVisible);
        }
    }

    @Override
    public String description() {
        return "Toggle layer visibility";
    }
}
