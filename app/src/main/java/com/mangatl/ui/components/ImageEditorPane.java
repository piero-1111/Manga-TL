package com.mangatl.ui.components;

import com.mangatl.models.Bubble;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * ImageEditorPane combina una imagen de pagina con los overlays de globos detectados.
 * Es un contenedor StackPane que coloca un ImageView en la base y un Pane
 * transparente encima donde se posicionan los BubbleOverlay. El pane de overlays
 * se escala junto con la imagen para que los globos queden alineados al redimensionar.
 */
public class ImageEditorPane extends StackPane {

    /**
     * Listener que recibe una region rectangular seleccionada por el usuario
     * en coordenadas de la imagen original (pixeles).
     */
    @FunctionalInterface
    public interface RegionSelectionListener {
        /**
         * Se invoca al soltar el raton tras dibujar una seleccion valida.
         * @param x coordenada X de la seleccion en pixeles de imagen
         * @param y coordenada Y de la seleccion en pixeles de imagen
         * @param width ancho de la seleccion en pixeles de imagen
         * @param height alto de la seleccion en pixeles de imagen
         */
        void onRegionSelected(int x, int y, int width, int height);
    }

    // Imagen de la pagina mostrada (para conocer sus dimensiones en pixeles)
    private Image image;
    // ImageView que muestra la pagina del manga/manhwa
    private final ImageView imageView;
    // Pane transparente que contiene los BubbleOverlay posicionados sobre la imagen
    private final Pane overlayPane;
    // Callback que se invoca cuando un Bubble es editado por el usuario
    private final Consumer<Bubble> onBubbleEdit;
    // true si los overlays solo son areas clicables sin caja visible
    private final boolean transparentOverlays;
    // Overlays creados para poder refrescarlos y darles layout explicito
    private final List<BubbleOverlay> overlays = new ArrayList<>();
    // Rectangulo visual de seleccion manual de zona
    private final Rectangle selectionRectangle;
    // Indica si el usuario puede arrastrar para seleccionar una zona
    private boolean selectionEnabled;
    // Listener de seleccion de region (puede ser null en la vista original)
    private RegionSelectionListener selectionListener;
    // Estado del arrastre actual de seleccion
    private boolean draggingSelection;
    private double dragStartPaneX;
    private double dragStartPaneY;

    /**
     * Constructor de ImageEditorPane.
     * Crea la vista de imagen y anade los overlays para cada Bubble proporcionado.
     * @param image la imagen de la pagina
     * @param bubbles lista de globos detectados en la imagen
     * @param onBubbleEdit callback invocado cuando un Bubble es editado
     */
    public ImageEditorPane(Image image, List<Bubble> bubbles, Consumer<Bubble> onBubbleEdit) {
        // Mantenemos el constructor original con overlays visibles
        this(image, bubbles, onBubbleEdit, false);
    }

    /**
     * Constructor de ImageEditorPane con control de overlays transparentes.
     * @param image la imagen de la pagina
     * @param bubbles lista de globos detectados en la imagen
     * @param onBubbleEdit callback invocado cuando un Bubble es editado
     * @param transparentOverlays true para mostrar solo areas clicables sin caja
     */
    public ImageEditorPane(Image image, List<Bubble> bubbles, Consumer<Bubble> onBubbleEdit,
                           boolean transparentOverlays) {
        // Guardamos la imagen y el callback para uso posterior
        this.image = image;
        this.onBubbleEdit = onBubbleEdit;
        this.transparentOverlays = transparentOverlays;

        // El panel debe poder encogerse al area disponible sin imponer el tamano original de la imagen
        this.setMinSize(0, 0);
        this.setPrefSize(0, 0);
        this.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        this.setAlignment(Pos.CENTER);

        // Creamos el ImageView y configuramos que preserve la proporcion de la imagen
        this.imageView = new ImageView(image);
        this.imageView.setPreserveRatio(true);
        this.imageView.setSmooth(true);

        // Creamos el Pane transparente que contendra los BubbleOverlay
        this.overlayPane = new Pane();
        // Hacemos que el Pane no capture clics fuera de los overlays
        this.overlayPane.setPickOnBounds(false);
        // Lo sacamos del layout automatico del StackPane: su tamano enorme (pixeles de la
        // imagen) haria crecer el panel y taparia la barra de botones del editor.
        this.overlayPane.setManaged(false);
        if (image != null) {
            this.overlayPane.resize(image.getWidth(), image.getHeight());
            this.overlayPane.setPrefSize(image.getWidth(), image.getHeight());
        }

        // Recortamos el contenido al area visible del panel para evitar desbordes sobre la UI
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(this.widthProperty());
        clip.heightProperty().bind(this.heightProperty());
        this.setClip(clip);

        // Rectangulo temporal para visualizar la seleccion manual de una zona
        this.selectionRectangle = new Rectangle();
        this.selectionRectangle.setManaged(false);
        this.selectionRectangle.setVisible(false);
        this.selectionRectangle.setMouseTransparent(true);
        this.selectionRectangle.setFill(Color.web("#7c5cff", 0.18));
        this.selectionRectangle.setStroke(Color.web("#a993ff"));
        this.selectionRectangle.setStrokeWidth(1.5);
        this.selectionRectangle.getStyleClass().add("selection-box");

        // Anadimos el ImageView primero y luego el overlayPane encima
        this.getChildren().addAll(imageView, overlayPane, selectionRectangle);

        // Recalculamos posicion y escala de los overlays cuando cambia la imagen o el panel
        this.imageView.layoutBoundsProperty().addListener((obs, oldBounds, newBounds) -> updateOverlayTransform());
        this.imageView.boundsInParentProperty().addListener((obs, oldBounds, newBounds) -> updateOverlayTransform());
        this.widthProperty().addListener((obs, oldValue, newValue) -> updateOverlayTransform());
        this.heightProperty().addListener((obs, oldValue, newValue) -> updateOverlayTransform());

        // Configuramos los eventos de arrastre para seleccion manual de regiones
        installSelectionHandlers();

        // Inicializamos los BubbleOverlay a partir de la lista recibida
        updateBubbles(bubbles);
        // Aplicamos la transformacion inicial por si el layout ya tiene dimensiones
        updateOverlayTransform();
    }

    /**
     * Instala los manejadores de raton para dibujar una seleccion sobre la imagen.
     */
    private void installSelectionHandlers() {
        // Al pulsar dentro de la imagen (con seleccion activa) iniciamos el arrastre
        this.setOnMousePressed(event -> {
            if (!selectionEnabled || image == null || event.getButton() != javafx.scene.input.MouseButton.PRIMARY) {
                return;
            }
            double[] point = clampToImage(event.getX(), event.getY());
            if (point == null) {
                return;
            }
            draggingSelection = true;
            dragStartPaneX = point[0];
            dragStartPaneY = point[1];
            updateSelectionRectangle(point[0], point[1], point[0], point[1]);
            selectionRectangle.setVisible(true);
            event.consume();
        });
        // Mientras se arrastra actualizamos el rectangulo visual
        this.setOnMouseDragged(event -> {
            if (!selectionEnabled || !draggingSelection) {
                return;
            }
            double[] point = clampToImage(event.getX(), event.getY());
            if (point == null) {
                return;
            }
            updateSelectionRectangle(dragStartPaneX, dragStartPaneY, point[0], point[1]);
            event.consume();
        });
        // Al soltar convertimos la seleccion a pixeles de imagen y notificamos
        this.setOnMouseReleased(event -> {
            if (!selectionEnabled || !draggingSelection) {
                return;
            }
            draggingSelection = false;
            double[] point = clampToImage(event.getX(), event.getY());
            selectionRectangle.setVisible(false);
            if (point == null || selectionListener == null) {
                return;
            }
            reportSelection(dragStartPaneX, dragStartPaneY, point[0], point[1]);
            event.consume();
        });
    }

    /**
     * Limita una coordenada del panel al area realmente ocupada por la imagen.
     * @param paneX coordenada X en el panel
     * @param paneY coordenada Y en el panel
     * @return arreglo {x, y} limitado a la imagen o null si no hay imagen visible
     */
    private double[] clampToImage(double paneX, double paneY) {
        // Sin bounds validos no se puede seleccionar
        if (image == null) {
            return null;
        }
        Bounds bounds = imageView.getBoundsInParent();
        if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
            return null;
        }
        double clampedX = Math.max(bounds.getMinX(), Math.min(bounds.getMaxX(), paneX));
        double clampedY = Math.max(bounds.getMinY(), Math.min(bounds.getMaxY(), paneY));
        return new double[]{clampedX, clampedY};
    }

    /**
     * Actualiza la posicion y tamano del rectangulo visual de seleccion.
     * @param x1 primera coordenada X en el panel
     * @param y1 primera coordenada Y en el panel
     * @param x2 segunda coordenada X en el panel
     * @param y2 segunda coordenada Y en el panel
     */
    private void updateSelectionRectangle(double x1, double y1, double x2, double y2) {
        // El rectangulo cubre el area entre ambos puntos sin importar la direccion del arrastre
        double left = Math.min(x1, x2);
        double top = Math.min(y1, y2);
        double width = Math.abs(x2 - x1);
        double height = Math.abs(y2 - y1);
        selectionRectangle.setLayoutX(left);
        selectionRectangle.setLayoutY(top);
        selectionRectangle.setWidth(width);
        selectionRectangle.setHeight(height);
    }

    /**
     * Convierte una seleccion en coordenadas del panel a pixeles de la imagen y avisa al listener.
     * @param x1 primera coordenada X en el panel
     * @param y1 primera coordenada Y en el panel
     * @param x2 segunda coordenada X en el panel
     * @param y2 segunda coordenada Y en el panel
     */
    private void reportSelection(double x1, double y1, double x2, double y2) {
        // Traducimos el area usando los bounds actuales del ImageView
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return;
        }
        Bounds bounds = imageView.getBoundsInParent();
        if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
            return;
        }
        double scaleX = image.getWidth() / bounds.getWidth();
        double scaleY = image.getHeight() / bounds.getHeight();
        double imgX1 = (Math.min(x1, x2) - bounds.getMinX()) * scaleX;
        double imgY1 = (Math.min(y1, y2) - bounds.getMinY()) * scaleY;
        double imgX2 = (Math.max(x1, x2) - bounds.getMinX()) * scaleX;
        double imgY2 = (Math.max(y1, y2) - bounds.getMinY()) * scaleY;
        int ix = (int) Math.max(0, Math.round(imgX1));
        int iy = (int) Math.max(0, Math.round(imgY1));
        int iw = (int) Math.min(image.getWidth() - ix, Math.round(imgX2 - imgX1));
        int ih = (int) Math.min(image.getHeight() - iy, Math.round(imgY2 - imgY1));
        // Descartamos selecciones demasiado pequenas por clics accidentales
        if (iw < 4 || ih < 4) {
            return;
        }
        selectionListener.onRegionSelected(ix, iy, iw, ih);
    }

    /**
     * Activa o desactiva el modo de seleccion manual de regiones.
     * @param enabled true para permitir arrastrar selecciones
     */
    public void setSelectionEnabled(boolean enabled) {
        // Guardamos el estado y bloqueamos los overlays para que no roben el arrastre
        this.selectionEnabled = enabled;
        this.draggingSelection = false;
        this.overlayPane.setMouseTransparent(enabled);
        this.setCursor(enabled ? Cursor.CROSSHAIR : Cursor.DEFAULT);
        if (!enabled) {
            this.selectionRectangle.setVisible(false);
        }
    }

    /**
     * Registra el callback que recibe las regiones seleccionadas manualmente.
     * @param listener listener de seleccion (puede ser null)
     */
    public void setRegionSelectionListener(RegionSelectionListener listener) {
        // Se usa solo en la vista donde el usuario puede marcar texto no detectado
        this.selectionListener = listener;
    }

    /**
     * Reemplaza la imagen mostrada manteniendo los overlays y su alineacion.
     * Se usa para refrescar el render final tras editar una traduccion.
     * @param newImage nueva imagen a mostrar (ignorada si es null)
     */
    public void updateImage(Image newImage) {
        // Protegemos contra imagenes nulas
        if (newImage == null) {
            return;
        }
        this.image = newImage;
        this.imageView.setImage(newImage);
        if (newImage.getWidth() > 0 && newImage.getHeight() > 0) {
            this.overlayPane.resize(newImage.getWidth(), newImage.getHeight());
            this.overlayPane.setPrefSize(newImage.getWidth(), newImage.getHeight());
        }
        updateOverlayTransform();
    }

    /**
     * Ajusta el layout del panel y recoloca los overlays tras cada pasada de layout.
     */
    @Override
    protected void layoutChildren() {
        // Dejamos que StackPane centre el ImageView escalado
        super.layoutChildren();
        // Alineamos el pane de overlays con la imagen realmente mostrada
        updateOverlayTransform();
        // Los overlays son nodos no gestionados: forzamos su layout interno
        for (BubbleOverlay overlay : overlays) {
            layoutOverlay(overlay);
        }
    }

    /**
     * Aplica CSS, tamano y layout a un overlay no gestionado por el padre.
     * @param overlay overlay que debe medir y colocar su contenido interno
     */
    private void layoutOverlay(BubbleOverlay overlay) {
        // Sin este paso el StackPane interno puede quedar con tamano cero y no mostrar texto
        overlay.applyCss();
        overlay.resize(overlay.getPrefWidth(), overlay.getPrefHeight());
        overlay.layout();
    }

    /**
     * Ajusta la escala y posicion del overlayPane para igualar el tamano y centro
     * de la imagen mostrada por el ImageView. Al estar ambos centrados, escalar el
     * overlay sobre su centro mantiene la alineacion exacta con los globos.
     */
    private void updateOverlayTransform() {
        // Sin imagen o sin dimensiones validas no hay nada que transformar
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return;
        }
        Bounds bounds = imageView.getBoundsInParent();
        if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
            return;
        }
        // Escala necesaria para pasar de pixeles de la imagen original a pixeles mostrados
        double scaleX = bounds.getWidth() / image.getWidth();
        double scaleY = bounds.getHeight() / image.getHeight();
        this.overlayPane.resize(image.getWidth(), image.getHeight());
        this.overlayPane.setScaleX(scaleX);
        this.overlayPane.setScaleY(scaleY);
        // El escalado usa el centro como pivote, por lo que centramos el pane en la imagen
        double centerX = (bounds.getMinX() + bounds.getMaxX()) / 2.0;
        double centerY = (bounds.getMinY() + bounds.getMaxY()) / 2.0;
        this.overlayPane.setLayoutX(centerX - image.getWidth() / 2.0);
        this.overlayPane.setLayoutY(centerY - image.getHeight() / 2.0);
    }

    /**
     * Vincula el tamano del ImageView al tamano de una Region externa.
     * Esto permite que la imagen escale para llenar la region proporcionada
     * respetando la relacion de aspecto.
     * @param region la Region a la que vincular el tamano del ImageView
     */
    public void bindSize(Region region) {
        // Vinculamos fitWidth/fitHeight del ImageView a las propiedades de la region
        this.imageView.fitWidthProperty().bind(region.widthProperty());
        this.imageView.fitHeightProperty().bind(region.heightProperty());
    }

    /**
     * Actualiza la lista de globos mostrados: limpia el overlay y recrea los BubbleOverlay.
     * @param bubbles nueva lista de Bubble que se deben dibujar sobre la imagen
     */
    public void updateBubbles(List<Bubble> bubbles) {
        // Limpiamos cualquier overlay previo para evitar duplicados
        overlayPane.getChildren().clear();
        overlays.clear();
        // Si la lista es nula no hacemos nada mas
        if (bubbles == null) {
            return;
        }
        // Por cada Bubble creamos un BubbleOverlay y lo agregamos al Pane
        for (Bubble b : bubbles) {
            BubbleOverlay overlay = new BubbleOverlay(b, onBubbleEdit, transparentOverlays);
            // El Pane posiciona a sus hijos con layoutX/layoutY en pixeles de la imagen
            overlay.setManaged(false);
            overlays.add(overlay);
            overlayPane.getChildren().add(overlay);
            // Los nodos no gestionados necesitan un layout explicito para mostrar su contenido
            layoutOverlay(overlay);
        }
    }

    /**
     * Refresca el texto de un overlay cuando su traduccion cambia desde un panel externo.
     * @param bubble globo cuyo texto fue actualizado
     */
    public void refreshBubble(Bubble bubble) {
        // Buscamos por identidad de modelo para no confundir globos con el mismo id
        for (BubbleOverlay overlay : overlays) {
            if (overlay.getBubble() == bubble) {
                overlay.refreshText();
                layoutOverlay(overlay);
                return;
            }
        }
    }
}
