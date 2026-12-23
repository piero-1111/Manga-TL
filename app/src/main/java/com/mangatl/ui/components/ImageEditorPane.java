package com.mangatl.ui.components;

import com.mangatl.editor.CoordinateMapper;
import com.mangatl.editor.EditorTool;
import com.mangatl.models.Bubble;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * ImageEditorPane combina una imagen de pagina con los overlays de globos,
 * seleccion con tiradores, herramientas de texto/region/mascara/pan y zoom.
 * Las conversiones de coordenadas usan CoordinateMapper para que el raton,
 * los overlays y el render final compartan el mismo sistema de coordenadas.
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

    /**
     * Listener de gestos de movimiento/redimensionado de bloques.
     */
    public interface ElementGestureListener {
        /**
         * Notifica el fin de un arrastre de movimiento.
         * @param bubble bloque movido
         * @param oldX x anterior
         * @param oldY y anterior
         * @param newX x nuevo
         * @param newY y nuevo
         */
        void onBubbleMoved(Bubble bubble, int oldX, int oldY, int newX, int newY);

        /**
         * Notifica el fin de un redimensionado.
         * @param bubble bloque redimensionado
         * @param oldX x anterior
         * @param oldY y anterior
         * @param oldWidth ancho anterior
         * @param oldHeight alto anterior
         * @param newX x nuevo
         * @param newY y nuevo
         * @param newWidth ancho nuevo
         * @param newHeight alto nuevo
         */
        void onBubbleResized(Bubble bubble, int oldX, int oldY, int oldWidth, int oldHeight,
                             int newX, int newY, int newWidth, int newHeight);
    }

    /**
     * Listener para crear un bloque de texto manual con la herramienta TEXT.
     */
    @FunctionalInterface
    public interface TextBlockCreationListener {
        /**
         * Solicita crear un bloque en la region indicada.
         * @param x x en pixeles de imagen
         * @param y y en pixeles de imagen
         * @param width ancho en pixeles
         * @param height alto en pixeles
         */
        void onTextBlockRequested(int x, int y, int width, int height);
    }

    /**
     * Listener para trazos de mascara de limpieza (pincel o borrador).
     */
    @FunctionalInterface
    public interface MaskStrokeListener {
        /**
         * Recibe un trazo completo al soltar el raton.
         * @param points puntos del trazo en pixeles de imagen
         * @param radius radio del pincel en pixeles
         * @param erase true si el trazo es de borrador
         */
        void onMaskStroke(List<double[]> points, double radius, boolean erase);
    }

    // Modos internos de arrastre
    private static final int DRAG_NONE = 0;
    private static final int DRAG_MANUAL_REGION = 1;
    private static final int DRAG_MOVE = 2;
    private static final int DRAG_RESIZE = 3;
    private static final int DRAG_CREATE_TEXT = 4;
    private static final int DRAG_MASK = 5;
    private static final int DRAG_PAN = 6;

    // Imagen de la pagina mostrada (para conocer sus dimensiones en pixeles)
    private Image image;
    // ImageView que muestra la pagina del manga/manhwa
    private final ImageView imageView;
    // Pane transparente que contiene los BubbleOverlay posicionados sobre la imagen
    private final Pane overlayPane;
    // Callback legado cuando un Bubble es editado por el usuario
    private final Consumer<Bubble> onBubbleEdit;
    // true si los overlays solo son areas clicables sin caja visible
    private final boolean transparentOverlays;
    // Overlays creados para poder refrescarlos y darles layout explicito
    private final List<BubbleOverlay> overlays = new ArrayList<>();
    // Lista de globos actualmente mostrada (referencia al modelo de la pagina)
    private List<Bubble> bubbles = new ArrayList<>();
    // Rectangulo visual de seleccion manual de zona o creacion de texto
    private final Rectangle selectionRectangle;
    // Borde y tiradores de seleccion de bloque
    private final Rectangle selectionBorder;
    private final Rectangle[] selectionHandles = new Rectangle[4];
    // Preview de trazo de mascara
    private final Path maskPreview;
    // Indica si el usuario puede arrastrar para seleccionar una zona (modo legado)
    private boolean selectionEnabled;
    // Listener de seleccion de region (puede ser null en la vista original)
    private RegionSelectionListener selectionListener;
    // Herramienta activa del lienzo
    private EditorTool tool = EditorTool.SELECT;
    // Bloque seleccionado actualmente
    private Bubble selectedBubble;
    // Listeners opcionales de edicion
    private ElementGestureListener gestureListener;
    private BiConsumer<Bubble, String> textEditHandler;
    private Consumer<Bubble> bubbleSelectionListener;
    private TextBlockCreationListener textBlockCreationListener;
    private MaskStrokeListener maskStrokeListener;

    // Zoom y pan del lienzo (sin modificar coordenadas del documento)
    private double zoom = 1.0;
    private double panX = 0.0;
    private double panY = 0.0;

    // Estado del arrastre actual
    private int dragMode = DRAG_NONE;
    private double dragStartLocalX;
    private double dragStartLocalY;
    private double dragStartImageX;
    private double dragStartImageY;
    // Punto de inicio (en coordenadas del pane) de una seleccion/creacion
    private double dragStartPaneX;
    private double dragStartPaneY;
    private double panStartX;
    private double panStartY;
    // Geometria original del bloque al iniciar mover/redimensionar
    private int dragOrigX;
    private int dragOrigY;
    private int dragOrigWidth;
    private int dragOrigHeight;
    private int activeHandle = -1;
    private boolean dragMoved;
    // Puntos del trazo de mascara actual
    private final List<double[]> maskPoints = new ArrayList<>();
    private boolean maskEraseMode;
    private boolean draggingSelection;

    /**
     * Constructor de ImageEditorPane.
     * @param image la imagen de la pagina
     * @param bubbles lista de globos detectados en la imagen
     * @param onBubbleEdit callback invocado cuando un Bubble es editado
     */
    public ImageEditorPane(Image image, List<Bubble> bubbles, Consumer<Bubble> onBubbleEdit) {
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
        this.image = image;
        this.onBubbleEdit = onBubbleEdit;
        this.transparentOverlays = transparentOverlays;

        this.setMinSize(0, 0);
        this.setPrefSize(0, 0);
        this.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        this.setAlignment(Pos.CENTER);

        this.imageView = new ImageView(image);
        this.imageView.setPreserveRatio(true);
        this.imageView.setSmooth(true);

        this.overlayPane = new Pane();
        this.overlayPane.setPickOnBounds(false);
        this.overlayPane.setManaged(false);
        if (image != null) {
            this.overlayPane.resize(image.getWidth(), image.getHeight());
            this.overlayPane.setPrefSize(image.getWidth(), image.getHeight());
        }

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(this.widthProperty());
        clip.heightProperty().bind(this.heightProperty());
        this.setClip(clip);

        this.selectionRectangle = new Rectangle();
        this.selectionRectangle.setManaged(false);
        this.selectionRectangle.setVisible(false);
        this.selectionRectangle.setMouseTransparent(true);
        this.selectionRectangle.setFill(Color.web("#7c5cff", 0.18));
        this.selectionRectangle.setStroke(Color.web("#a993ff"));
        this.selectionRectangle.setStrokeWidth(1.5);
        this.selectionRectangle.getStyleClass().add("selection-box");

        this.selectionBorder = new Rectangle();
        this.selectionBorder.setManaged(false);
        this.selectionBorder.setMouseTransparent(true);
        this.selectionBorder.setFill(Color.TRANSPARENT);
        this.selectionBorder.setStroke(Color.web("#00c2ff"));
        this.selectionBorder.setStrokeWidth(2.0);
        this.selectionBorder.setVisible(false);
        for (int i = 0; i < selectionHandles.length; i++) {
            Rectangle handle = new Rectangle(8, 8);
            handle.setManaged(false);
            handle.setMouseTransparent(true);
            handle.setFill(Color.web("#00c2ff"));
            handle.setStroke(Color.WHITE);
            handle.setStrokeWidth(1.0);
            handle.setVisible(false);
            selectionHandles[i] = handle;
        }

        this.maskPreview = new Path();
        this.maskPreview.setManaged(false);
        this.maskPreview.setMouseTransparent(true);
        this.maskPreview.setStroke(Color.web("#ff5252", 0.8));
        this.maskPreview.setFill(Color.TRANSPARENT);
        this.maskPreview.setStrokeWidth(12.0);
        this.maskPreview.setVisible(false);

        this.getChildren().addAll(imageView, overlayPane, selectionRectangle, selectionBorder);
        this.getChildren().addAll(selectionHandles);
        this.getChildren().add(maskPreview);

        this.imageView.layoutBoundsProperty().addListener((obs, oldBounds, newBounds) -> updateOverlayTransform());
        this.imageView.boundsInParentProperty().addListener((obs, oldBounds, newBounds) -> updateOverlayTransform());
        this.widthProperty().addListener((obs, oldValue, newValue) -> updateOverlayTransform());
        this.heightProperty().addListener((obs, oldValue, newValue) -> updateOverlayTransform());

        installInputHandlers();
        updateBubbles(bubbles);
        updateOverlayTransform();
    }

    /**
     * Registra los listeners externos de edicion del lienzo.
     * @param listener listener de gestos de mover/redimensionar
     */
    public void setElementGestureListener(ElementGestureListener listener) {
        this.gestureListener = listener;
    }

    /**
     * Registra el manejador de confirmacion de edicion de texto en overlay.
     * @param handler consumidor (bubble, nuevoTexto)
     */
    public void setTextEditHandler(BiConsumer<Bubble, String> handler) {
        this.textEditHandler = handler;
    }

    /**
     * Registra el listener de seleccion de bloque.
     * @param listener consumidor del bloque seleccionado (o null)
     */
    public void setBubbleSelectionListener(Consumer<Bubble> listener) {
        this.bubbleSelectionListener = listener;
    }

    /**
     * Registra el listener de creacion de bloques manuales.
     * @param listener listener de creacion
     */
    public void setTextBlockCreationListener(TextBlockCreationListener listener) {
        this.textBlockCreationListener = listener;
    }

    /**
     * Registra el listener de trazos de mascara.
     * @param listener listener de mascara
     */
    public void setMaskStrokeListener(MaskStrokeListener listener) {
        this.maskStrokeListener = listener;
    }

    /**
     * Establece la herramienta activa del lienzo.
     * @param tool herramienta a activar
     */
    public void setEditorTool(EditorTool tool) {
        this.tool = tool != null ? tool : EditorTool.SELECT;
        this.dragMode = DRAG_NONE;
        this.selectionRectangle.setVisible(false);
        this.maskPreview.setVisible(false);
        this.maskPoints.clear();
        updateOverlayInteraction();
        updateCursor();
        updateSelectionVisual();
    }

    /**
     * Ajusta si los overlays reciben el raton: solo con la herramienta Select
     * (o pan) para que las herramientas de dibujo trabajen sobre el lienzo.
     */
    private void updateOverlayInteraction() {
        boolean interactive = !selectionEnabled && tool == EditorTool.SELECT;
        this.overlayPane.setMouseTransparent(!interactive);
    }

    /**
     * Devuelve la herramienta activa.
     * @return herramienta actual
     */
    public EditorTool getEditorTool() {
        return tool;
    }

    /**
     * Selecciona programaticamente un bloque y actualiza los tiradores.
     * @param bubble bloque a seleccionar (null para limpiar seleccion)
     */
    public void selectBubble(Bubble bubble) {
        this.selectedBubble = bubble;
        updateSelectionVisual();
        if (bubbleSelectionListener != null) {
            bubbleSelectionListener.accept(bubble);
        }
    }

    /**
     * Devuelve el bloque seleccionado actualmente.
     * @return bloque seleccionado o null
     */
    public Bubble getSelectedBubble() {
        return selectedBubble;
    }

    /**
     * Aplica un factor de zoom relativo al ajuste actual.
     * @param factor multiplicador de zoom
     */
    public void zoomBy(double factor) {
        this.zoom = Math.max(0.25, Math.min(4.0, this.zoom * factor));
        updateOverlayTransform();
    }

    /**
     * Restablece zoom y pan al ajuste inicial.
     */
    public void resetView() {
        this.zoom = 1.0;
        this.panX = 0.0;
        this.panY = 0.0;
        updateOverlayTransform();
    }

    /**
     * Devuelve el zoom actual.
     * @return factor de zoom
     */
    public double getZoom() {
        return zoom;
    }

    /**
     * Crea un mapper con las dimensiones actuales del lienzo y zoom/pan.
     * @return CoordinateMapper o null si no hay imagen
     */
    public CoordinateMapper createMapper() {
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return null;
        }
        return new CoordinateMapper((int) Math.round(image.getWidth()), (int) Math.round(image.getHeight()),
                Math.max(1.0, getWidth()), Math.max(1.0, getHeight()), zoom, panX, panY);
    }

    /**
     * Convierte un evento a coordenadas de imagen limitadas.
     * @param sceneX x de escena
     * @param sceneY y de escena
     * @return {x, y} en pixeles de imagen
     */
    private double[] sceneToImage(double sceneX, double sceneY) {
        CoordinateMapper mapper = createMapper();
        if (mapper == null) {
            return null;
        }
        Point2D local = this.sceneToLocal(sceneX, sceneY);
        double[] imagePoint = mapper.screenToImage(local.getX(), local.getY());
        return mapper.clampToImage(imagePoint[0], imagePoint[1]);
    }

    /**
     * Instala todos los manejadores de raton, rueda y herramientas.
     */
    private void installInputHandlers() {
        this.setOnMousePressed(event -> {
            if (image == null) {
                return;
            }
            if (event.getButton() == MouseButton.MIDDLE || tool == EditorTool.PAN) {
                dragMode = DRAG_PAN;
                Point2D local = sceneToLocal(event.getSceneX(), event.getSceneY());
                dragStartLocalX = local.getX();
                dragStartLocalY = local.getY();
                panStartX = panX;
                panStartY = panY;
                setCursor(Cursor.CLOSED_HAND);
                event.consume();
                return;
            }
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            Point2D localPoint = sceneToLocal(event.getSceneX(), event.getSceneY());
            double[] imagePoint = sceneToImage(event.getSceneX(), event.getSceneY());
            if (imagePoint == null) {
                return;
            }
            if (selectionEnabled || tool == EditorTool.REGION) {
                CoordinateMapper mapper = createMapper();
                double[] screen = mapper.imageToScreen(imagePoint[0], imagePoint[1]);
                draggingSelection = true;
                dragMode = DRAG_MANUAL_REGION;
                dragStartPaneX = screen[0];
                dragStartPaneY = screen[1];
                updateSelectionRectangle(screen[0], screen[1], screen[0], screen[1]);
                selectionRectangle.setVisible(true);
                event.consume();
                return;
            }
            if (tool == EditorTool.MASK_BRUSH || tool == EditorTool.MASK_ERASER) {
                dragMode = DRAG_MASK;
                maskEraseMode = tool == EditorTool.MASK_ERASER;
                maskPoints.clear();
                maskPoints.add(new double[]{imagePoint[0], imagePoint[1]});
                maskPreview.setVisible(true);
                maskPreview.setStroke(maskEraseMode ? Color.web("#ffb300", 0.85) : Color.web("#ff5252", 0.85));
                updateMaskPreview();
                event.consume();
                return;
            }
            if (tool == EditorTool.TEXT) {
                dragMode = DRAG_CREATE_TEXT;
                dragStartLocalX = localPoint.getX();
                dragStartLocalY = localPoint.getY();
                dragStartImageX = imagePoint[0];
                dragStartImageY = imagePoint[1];
                selectionRectangle.setVisible(true);
                updateSelectionRectangle(localPoint.getX(), localPoint.getY(), localPoint.getX(), localPoint.getY());
                event.consume();
                return;
            }
            // Herramienta SELECT: primero tiradores del bloque seleccionado
            if (event.getClickCount() >= 2) {
                return;
            }
            CoordinateMapper mapper = createMapper();
            int handle = hitTestHandle(mapper, localPoint.getX(), localPoint.getY());
            if (handle >= 0 && selectedBubble != null) {
                dragMode = DRAG_RESIZE;
                activeHandle = handle;
                dragStartLocalX = localPoint.getX();
                dragStartLocalY = localPoint.getY();
                dragStartImageX = imagePoint[0];
                dragStartImageY = imagePoint[1];
                // Capturamos la geometria actual para redimensionar limpiamente
                dragOrigX = selectedBubble.getX();
                dragOrigY = selectedBubble.getY();
                dragOrigWidth = selectedBubble.getWidth();
                dragOrigHeight = selectedBubble.getHeight();
                dragMoved = false;
                event.consume();
                return;
            }
            Bubble hit = hitTestBubble(imagePoint[0], imagePoint[1]);
            if (hit != null) {
                selectBubble(hit);
                dragMode = DRAG_MOVE;
                dragStartLocalX = localPoint.getX();
                dragStartLocalY = localPoint.getY();
                dragStartImageX = imagePoint[0];
                dragStartImageY = imagePoint[1];
                dragOrigX = hit.getX();
                dragOrigY = hit.getY();
                dragOrigWidth = hit.getWidth();
                dragOrigHeight = hit.getHeight();
                dragMoved = false;
            } else {
                selectBubble(null);
            }
        });

        this.setOnMouseDragged(event -> {
            if (dragMode == DRAG_NONE || image == null) {
                return;
            }
            if (dragMode == DRAG_PAN) {
                Point2D local = sceneToLocal(event.getSceneX(), event.getSceneY());
                panX = panStartX + (local.getX() - dragStartLocalX);
                panY = panStartY + (local.getY() - dragStartLocalY);
                updateOverlayTransform();
                event.consume();
                return;
            }
            if (dragMode == DRAG_MANUAL_REGION) {
                double[] imagePoint = sceneToImage(event.getSceneX(), event.getSceneY());
                if (imagePoint == null) {
                    return;
                }
                CoordinateMapper mapper = createMapper();
                double[] screen = mapper.imageToScreen(imagePoint[0], imagePoint[1]);
                updateSelectionRectangle(dragStartPaneX, dragStartPaneY, screen[0], screen[1]);
                event.consume();
                return;
            }
            if (dragMode == DRAG_CREATE_TEXT) {
                double[] imagePoint = sceneToImage(event.getSceneX(), event.getSceneY());
                if (imagePoint == null) {
                    return;
                }
                CoordinateMapper mapper = createMapper();
                double[] screen = mapper.imageToScreen(imagePoint[0], imagePoint[1]);
                updateSelectionRectangle(dragStartPaneX, dragStartPaneY, screen[0], screen[1]);
                event.consume();
                return;
            }
            if (dragMode == DRAG_MASK) {
                double[] imagePoint = sceneToImage(event.getSceneX(), event.getSceneY());
                if (imagePoint == null) {
                    return;
                }
                if (!maskPoints.isEmpty()) {
                    double[] last = maskPoints.get(maskPoints.size() - 1);
                    if (Math.hypot(imagePoint[0] - last[0], imagePoint[1] - last[1]) < 1.5) {
                        return;
                    }
                }
                maskPoints.add(new double[]{imagePoint[0], imagePoint[1]});
                updateMaskPreview();
                event.consume();
                return;
            }
            double[] imagePoint = sceneToImage(event.getSceneX(), event.getSceneY());
            if (imagePoint == null) {
                return;
            }
            CoordinateMapper mapper = createMapper();
            if (dragMode == DRAG_MOVE && selectedBubble != null) {
                int dx = (int) Math.round(imagePoint[0] - dragStartImageX);
                int dy = (int) Math.round(imagePoint[1] - dragStartImageY);
                int maxX = Math.max(0, mapper.getImageWidth() - selectedBubble.getWidth());
                int maxY = Math.max(0, mapper.getImageHeight() - selectedBubble.getHeight());
                int newX = Math.max(0, Math.min(maxX, dragOrigX + dx));
                int newY = Math.max(0, Math.min(maxY, dragOrigY + dy));
                selectedBubble.setX(newX);
                selectedBubble.setY(newY);
                dragMoved = true;
                syncOverlayGeometry();
                updateSelectionVisual();
                event.consume();
            } else if (dragMode == DRAG_RESIZE && selectedBubble != null) {
                int dx = (int) Math.round(imagePoint[0] - dragStartImageX);
                int dy = (int) Math.round(imagePoint[1] - dragStartImageY);
                double left = dragOrigX;
                double top = dragOrigY;
                double right = dragOrigX + dragOrigWidth;
                double bottom = dragOrigY + dragOrigHeight;
                // handle 0=TL, 1=TR, 2=BL, 3=BR
                if (activeHandle == 0 || activeHandle == 2) {
                    left = dragOrigX + dx;
                } else {
                    right = dragOrigX + dragOrigWidth + dx;
                }
                if (activeHandle == 0 || activeHandle == 1) {
                    top = dragOrigY + dy;
                } else {
                    bottom = dragOrigY + dragOrigHeight + dy;
                }
                double[] rect = mapper.clampImageRect(Math.min(left, right), Math.min(top, bottom),
                        Math.abs(right - left), Math.abs(bottom - top), 12.0, 12.0);
                selectedBubble.setX((int) Math.round(rect[0]));
                selectedBubble.setY((int) Math.round(rect[1]));
                selectedBubble.setWidth(Math.max(8, (int) Math.round(rect[2])));
                selectedBubble.setHeight(Math.max(8, (int) Math.round(rect[3])));
                dragMoved = true;
                syncOverlayGeometry();
                updateSelectionVisual();
                event.consume();
            }
        });

        this.setOnMouseReleased(event -> {
            if (dragMode == DRAG_NONE) {
                return;
            }
            int mode = dragMode;
            dragMode = DRAG_NONE;
            if (mode == DRAG_PAN) {
                updateCursor();
                event.consume();
                return;
            }
            if (mode == DRAG_MANUAL_REGION) {
                draggingSelection = false;
                double[] imagePoint = sceneToImage(event.getSceneX(), event.getSceneY());
                selectionRectangle.setVisible(false);
                CoordinateMapper mapper = createMapper();
                if (imagePoint != null && mapper != null) {
                    double[] start = mapper.screenToImage(dragStartPaneX, dragStartPaneY);
                    double[] clampedStart = mapper.clampToImage(start[0], start[1]);
                    double[] rect = mapper.clampImageRect(Math.min(clampedStart[0], imagePoint[0]),
                            Math.min(clampedStart[1], imagePoint[1]),
                            Math.abs(imagePoint[0] - clampedStart[0]),
                            Math.abs(imagePoint[1] - clampedStart[1]), 4.0, 4.0);
                    int ix = (int) Math.round(rect[0]);
                    int iy = (int) Math.round(rect[1]);
                    int iw = (int) Math.round(rect[2]);
                    int ih = (int) Math.round(rect[3]);
                    if (iw >= 4 && ih >= 4 && selectionListener != null) {
                        selectionListener.onRegionSelected(ix, iy, iw, ih);
                    }
                }
                event.consume();
                return;
            }
            if (mode == DRAG_CREATE_TEXT) {
                selectionRectangle.setVisible(false);
                if (textBlockCreationListener != null) {
                    CoordinateMapper mapper = createMapper();
                    double[] end = sceneToImage(event.getSceneX(), event.getSceneY());
                    if (mapper != null && end != null) {
                        double[] rect = mapper.clampImageRect(
                                Math.min(dragStartImageX, end[0]), Math.min(dragStartImageY, end[1]),
                                Math.abs(end[0] - dragStartImageX), Math.abs(end[1] - dragStartImageY), 8.0, 8.0);
                        int ix = (int) Math.round(rect[0]);
                        int iy = (int) Math.round(rect[1]);
                        int iw = (int) Math.round(rect[2]);
                        int ih = (int) Math.round(rect[3]);
                        // Un clic simple crea un bloque de tamano comodo
                        if (rect[2] <= 9.0 && rect[3] <= 9.0) {
                            iw = Math.min(120, mapper.getImageWidth() - ix);
                            ih = Math.min(60, mapper.getImageHeight() - iy);
                        }
                        textBlockCreationListener.onTextBlockRequested(ix, iy, iw, ih);
                    }
                }
                event.consume();
                return;
            }
            if (mode == DRAG_MASK) {
                maskPreview.setVisible(false);
                if (maskStrokeListener != null && !maskPoints.isEmpty()) {
                    List<double[]> copy = new ArrayList<>();
                    for (double[] p : maskPoints) {
                        copy.add(new double[]{p[0], p[1]});
                    }
                    maskStrokeListener.onMaskStroke(copy, 8.0, maskEraseMode);
                }
                maskPoints.clear();
                maskPreview.getElements().clear();
                event.consume();
                return;
            }
            if (mode == DRAG_MOVE && selectedBubble != null) {
                if (dragMoved && gestureListener != null) {
                    gestureListener.onBubbleMoved(selectedBubble, dragOrigX, dragOrigY,
                            selectedBubble.getX(), selectedBubble.getY());
                }
                dragMoved = false;
                syncOverlayGeometry();
                updateSelectionVisual();
                return;
            }
            if (mode == DRAG_RESIZE && selectedBubble != null) {
                if (dragMoved && gestureListener != null) {
                    gestureListener.onBubbleResized(selectedBubble, dragOrigX, dragOrigY,
                            dragOrigWidth, dragOrigHeight, selectedBubble.getX(), selectedBubble.getY(),
                            selectedBubble.getWidth(), selectedBubble.getHeight());
                }
                dragMoved = false;
                syncOverlayGeometry();
                updateSelectionVisual();
            }
        });

        // Rueda con Ctrl para zoom manteniendo el punto bajo el cursor
        this.addEventFilter(ScrollEvent.SCROLL, event -> {
            if (!event.isControlDown() || image == null) {
                return;
            }
            CoordinateMapper before = createMapper();
            if (before == null) {
                return;
            }
            Point2D local = this.sceneToLocal(event.getSceneX(), event.getSceneY());
            double[] imagePoint = before.screenToImage(local.getX(), local.getY());
            double factor = event.getDeltaY() > 0 ? 1.15 : 1.0 / 1.15;
            double newZoom = Math.max(0.25, Math.min(4.0, zoom * factor));
            CoordinateMapper centered = new CoordinateMapper(before.getImageWidth(), before.getImageHeight(),
                    Math.max(1.0, getWidth()), Math.max(1.0, getHeight()), newZoom, 0.0, 0.0);
            double[] screenNoPan = centered.imageToScreen(imagePoint[0], imagePoint[1]);
            zoom = newZoom;
            panX = local.getX() - screenNoPan[0];
            panY = local.getY() - screenNoPan[1];
            updateOverlayTransform();
            event.consume();
        });
    }

    /**
     * Actualiza el preview visual del trazo de mascara.
     */
    private void updateMaskPreview() {
        CoordinateMapper mapper = createMapper();
        if (mapper == null) {
            return;
        }
        maskPreview.getElements().clear();
        boolean first = true;
        for (double[] point : maskPoints) {
            double[] screen = mapper.imageToScreen(point[0], point[1]);
            if (first) {
                maskPreview.getElements().add(new MoveTo(screen[0], screen[1]));
                first = false;
            } else {
                maskPreview.getElements().add(new LineTo(screen[0], screen[1]));
            }
        }
        double scale = mapper.getScale();
        maskPreview.setStrokeWidth(Math.max(2.0, 16.0 * scale));
    }

    /**
     * Comprueba si un punto local esta sobre un tirador de esquina.
     * @param mapper mapper actual
     * @param localX x local
     * @param localY y local
     * @return indice de tirador o -1
     */
    private int hitTestHandle(CoordinateMapper mapper, double localX, double localY) {
        if (mapper == null || selectedBubble == null || tool != EditorTool.SELECT) {
            return -1;
        }
        double[] rect = mapper.imageRectToScreen(selectedBubble.getX(), selectedBubble.getY(),
                selectedBubble.getWidth(), selectedBubble.getHeight());
        double[][] corners = {{rect[0], rect[1]},
                {rect[0] + rect[2], rect[1]},
                {rect[0], rect[1] + rect[3]},
                {rect[0] + rect[2], rect[1] + rect[3]}};
        for (int i = 0; i < corners.length; i++) {
            if (Math.hypot(localX - corners[i][0], localY - corners[i][1]) <= 9.0) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Busca el globo visible mas superficial que contiene un punto de imagen.
     * @param imageX x en imagen
     * @param imageY y en imagen
     * @return globo encontrado o null
     */
    private Bubble hitTestBubble(double imageX, double imageY) {
        for (int i = overlays.size() - 1; i >= 0; i--) {
            BubbleOverlay overlay = overlays.get(i);
            Bubble bubble = overlay.getBubble();
            if (bubble == null || !bubble.isVisible()) {
                continue;
            }
            if (imageX >= bubble.getX() && imageX <= bubble.getX() + bubble.getWidth()
                    && imageY >= bubble.getY() && imageY <= bubble.getY() + bubble.getHeight()) {
                return bubble;
            }
        }
        return null;
    }

    /**
     * Actualiza el cursor segun la herramienta activa.
     */
    private void updateCursor() {
        if (selectionEnabled || tool == EditorTool.TEXT || tool == EditorTool.REGION
                || tool == EditorTool.MASK_BRUSH || tool == EditorTool.MASK_ERASER) {
            setCursor(Cursor.CROSSHAIR);
        } else if (tool == EditorTool.PAN) {
            setCursor(Cursor.OPEN_HAND);
        } else {
            setCursor(Cursor.DEFAULT);
        }
    }

    /**
     * Actualiza borde y tiradores del bloque seleccionado.
     */
    private void updateSelectionVisual() {
        CoordinateMapper mapper = createMapper();
        boolean show = mapper != null && selectedBubble != null && tool == EditorTool.SELECT
                && !selectionEnabled;
        selectionBorder.setVisible(show);
        for (Rectangle handle : selectionHandles) {
            handle.setVisible(show);
        }
        if (!show) {
            return;
        }
        double[] rect = mapper.imageRectToScreen(selectedBubble.getX(), selectedBubble.getY(),
                selectedBubble.getWidth(), selectedBubble.getHeight());
        selectionBorder.setX(rect[0]);
        selectionBorder.setY(rect[1]);
        selectionBorder.setWidth(Math.max(1, rect[2]));
        selectionBorder.setHeight(Math.max(1, rect[3]));
        double[][] corners = {{rect[0], rect[1]},
                {rect[0] + rect[2], rect[1]},
                {rect[0], rect[1] + rect[3]},
                {rect[0] + rect[2], rect[1] + rect[3]}};
        for (int i = 0; i < selectionHandles.length; i++) {
            selectionHandles[i].setX(corners[i][0] - 4);
            selectionHandles[i].setY(corners[i][1] - 4);
        }
    }

    /**
     * Actualiza la posicion y tamano del rectangulo visual de seleccion.
     * @param x1 primera x en coordenadas locales
     * @param y1 primera y en coordenadas locales
     * @param x2 segunda x en coordenadas locales
     * @param y2 segunda y en coordenadas locales
     */
    private void updateSelectionRectangle(double x1, double y1, double x2, double y2) {
        double left = Math.min(x1, x2);
        double top = Math.min(y1, y2);
        double width = Math.abs(x2 - x1);
        double height = Math.abs(y2 - y1);
        selectionRectangle.setX(left);
        selectionRectangle.setY(top);
        selectionRectangle.setWidth(width);
        selectionRectangle.setHeight(height);
    }

    /**
     * Activa o desactiva el modo legado de seleccion manual de regiones.
     * @param enabled true para permitir arrastrar selecciones
     */
    public void setSelectionEnabled(boolean enabled) {
        this.selectionEnabled = enabled;
        this.draggingSelection = false;
        updateOverlayInteraction();
        if (!enabled) {
            this.selectionRectangle.setVisible(false);
        }
        updateCursor();
        updateSelectionVisual();
    }

    /**
     * Registra el callback que recibe las regiones seleccionadas manualmente.
     * @param listener listener de seleccion (puede ser null)
     */
    public void setRegionSelectionListener(RegionSelectionListener listener) {
        this.selectionListener = listener;
    }

    /**
     * Reemplaza la imagen mostrada manteniendo los overlays y su alineacion.
     * @param newImage nueva imagen a mostrar (ignorada si es null)
     */
    public void updateImage(Image newImage) {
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
     * Ajusta el layout del panel y recoloca overlays y seleccion.
     */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        updateOverlayTransform();
        syncOverlayGeometry();
    }

    /**
     * Aplica CSS, tamano y layout a un overlay no gestionado por el padre.
     * @param overlay overlay que debe medir y colocar su contenido interno
     */
    private void layoutOverlay(BubbleOverlay overlay) {
        overlay.applyCss();
        overlay.resize(overlay.getPrefWidth(), overlay.getPrefHeight());
        overlay.layout();
    }

    /**
     * Actualiza la geometria de todos los overlays tras mover/redimensionar.
     */
    private void syncOverlayGeometry() {
        for (BubbleOverlay overlay : overlays) {
            Bubble bubble = overlay.getBubble();
            if (bubble == null) {
                continue;
            }
            overlay.syncGeometry();
            layoutOverlay(overlay);
        }
        if (selectedBubble != null && !overlays.isEmpty()) {
            updateSelectionVisual();
        }
    }

    /**
     * Ajusta escala, zoom/pan y posicion del overlayPane usando CoordinateMapper.
     */
    private void updateOverlayTransform() {
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return;
        }
        CoordinateMapper mapper = createMapper();
        if (mapper == null) {
            return;
        }
        double scale = mapper.getScale();
        double imgW = image.getWidth();
        double imgH = image.getHeight();
        // Sincronizamos la transformacion visual del ImageView con zoom/pan
        imageView.setScaleX(zoom);
        imageView.setScaleY(zoom);
        imageView.setTranslateX(panX);
        imageView.setTranslateY(panY);
        this.overlayPane.resize(imgW, imgH);
        this.overlayPane.setScaleX(scale);
        this.overlayPane.setScaleY(scale);
        // El escalado usa el centro como pivote; colocamos el borde superior izquierdo en offset
        this.overlayPane.setLayoutX(mapper.getOffsetX() - imgW / 2.0 + imgW * scale / 2.0);
        this.overlayPane.setLayoutY(mapper.getOffsetY() - imgH / 2.0 + imgH * scale / 2.0);
        updateSelectionVisual();
        if (maskPreview.isVisible()) {
            updateMaskPreview();
        }
    }

    /**
     * Vincula el tamano del ImageView al tamano de una Region externa.
     * @param region la Region a la que vincular el tamano del ImageView
     */
    public void bindSize(Region region) {
        this.imageView.fitWidthProperty().bind(region.widthProperty());
        this.imageView.fitHeightProperty().bind(region.heightProperty());
    }

    /**
     * Actualiza la lista de globos mostrados: limpia el overlay y recrea los BubbleOverlay.
     * @param bubbles nueva lista de Bubble que se deben dibujar sobre la imagen
     */
    public void updateBubbles(List<Bubble> bubbles) {
        overlayPane.getChildren().clear();
        overlays.clear();
        this.bubbles = bubbles != null ? bubbles : new ArrayList<>();
        if (selectedBubble != null && !this.bubbles.contains(selectedBubble)) {
            selectedBubble = null;
        }
        if (bubbles == null) {
            updateSelectionVisual();
            return;
        }
        for (Bubble b : bubbles) {
            if (b == null) {
                continue;
            }
            BubbleOverlay overlay = new BubbleOverlay(b, onBubbleEdit, transparentOverlays, textEditHandler);
            overlay.setManaged(false);
            overlays.add(overlay);
            overlayPane.getChildren().add(overlay);
            overlay.syncGeometry();
            layoutOverlay(overlay);
        }
        updateSelectionVisual();
    }

    /**
     * Refresca el texto y geometria de un overlay cuando su modelo cambia.
     * @param bubble globo cuyo texto fue actualizado
     */
    public void refreshBubble(Bubble bubble) {
        for (BubbleOverlay overlay : overlays) {
            if (overlay.getBubble() == bubble) {
                overlay.refreshText();
                overlay.syncGeometry();
                layoutOverlay(overlay);
                updateSelectionVisual();
                return;
            }
        }
    }
}
