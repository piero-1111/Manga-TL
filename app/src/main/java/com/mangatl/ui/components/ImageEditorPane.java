package com.mangatl.ui.components;

import com.mangatl.models.Bubble;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.util.List;
import java.util.function.Consumer;

/**
 * ImageEditorPane combina una imagen de página con los overlays de globos detectados.
 * Es un contenedor StackPane que coloca un ImageView en la base y un Pane transparente
 * encima donde se posicionan los BubbleOverlay correspondientes a cada Bubble.
 */
public class ImageEditorPane extends StackPane {

    // ImageView que muestra la página del manga/manhwa.
    private final ImageView imageView;
    // Pane transparente que contiene los BubbleOverlay posicionados sobre la imagen.
    private final Pane overlayPane;
    // Callback que se invoca cuando un Bubble es editado por el usuario.
    private final Consumer<Bubble> onBubbleEdit;

    /**
     * Constructor de ImageEditorPane.
     * Crea la vista de imagen y añade los overlays para cada Bubble proporcionado.
     * @param image la imagen de la página
     * @param bubbles lista de globos detectados en la imagen
     * @param onBubbleEdit callback invocado cuando un Bubble es editado
     */
    public ImageEditorPane(Image image, List<Bubble> bubbles, Consumer<Bubble> onBubbleEdit) {
        // Guardamos el callback para uso en updateBubbles y en la inicialización.
        this.onBubbleEdit = onBubbleEdit;

        // Creamos el ImageView y configuramos que preserve la proporción de la imagen.
        this.imageView = new ImageView(image);
        this.imageView.setPreserveRatio(true);
        // Nota: no vinculamos aquí el fitWidth/fitHeight al propio StackPane porque
        // queremos que el consumidor del componente decida a qué region enlazar el tamaño.
        // Para ello se provee el método público bindSize(Region) abajo.

        // Creamos el Pane transparente que contendrá los BubbleOverlay.
        this.overlayPane = new Pane();
        // Hacemos el Pane transparente para que deje ver la imagen debajo.
        this.overlayPane.setPickOnBounds(false);

        // Permitimos que este StackPane (ImageEditorPane) pueda crecer para llenar
        // todo el espacio disponible en el contenedor padre.
        this.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        // Añadimos el ImageView primero y luego el overlayPane encima en el StackPane.
        this.getChildren().addAll(imageView, overlayPane);

        // Inicializamos los BubbleOverlay a partir de la lista recibida.
        updateBubbles(bubbles);
    }

    /**
     * Vincula el tamaño del ImageView al tamaño de una Region externa.
     * Esto permite que la imagen escale para llenar la región proporcionada
     * respetando la relación de aspecto.
     * @param region la Region a la que vincular el tamaño del ImageView
     */
    public void bindSize(Region region) {
        // Vinculamos fitWidth/fitHeight del ImageView a las propiedades de la region.
        this.imageView.fitWidthProperty().bind(region.widthProperty());
        this.imageView.fitHeightProperty().bind(region.heightProperty());
    }

    /**
     * Actualiza la lista de globos mostrados: limpia el overlay y recrea los BubbleOverlay.
     * @param bubbles nueva lista de Bubble que se deben dibujar sobre la imagen
     */
    public void updateBubbles(List<Bubble> bubbles) {
        // Limpiamos cualquier overlay previo para evitar duplicados.
        overlayPane.getChildren().clear();
        // Si la lista es nula no hacemos nada más.
        if (bubbles == null) {
            return;
        }
        // Por cada Bubble creamos un BubbleOverlay y lo agregamos al Pane.
        for (Bubble b : bubbles) {
            // Creamos el overlay pasando el callback onBubbleEdit para notificar cambios.
            BubbleOverlay overlay = new BubbleOverlay(b, onBubbleEdit);
            // Agregamos el overlay al Pane; su posición ya fue establecida dentro del componente.
            overlayPane.getChildren().add(overlay);
        }
    }
}

