package com.mangatl.ui.screens;

import com.mangatl.config.AppConfig;
import com.mangatl.controllers.ScreenController;
import com.mangatl.controllers.TranslationController;
import com.mangatl.editor.AddTextBlockCommand;
import com.mangatl.editor.ChangeTextStyleCommand;
import com.mangatl.editor.CommandHistory;
import com.mangatl.editor.DeleteTextBlockCommand;
import com.mangatl.editor.EditTextCommand;
import com.mangatl.editor.EditorCommand;
import com.mangatl.editor.EditorTool;
import com.mangatl.editor.ModifyCleaningMaskCommand;
import com.mangatl.editor.MoveElementCommand;
import com.mangatl.editor.ResizeElementCommand;
import com.mangatl.editor.ToggleLayerVisibilityCommand;
import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Layer;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.models.Project;
import com.mangatl.models.TextStyle;
import com.mangatl.models.WorkflowStage;
import com.mangatl.render.PageRenderer;
import com.mangatl.services.ExportService;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.FormatHandlerFactory;
import com.mangatl.services.ProjectStore;
import com.mangatl.ui.components.ImageEditorPane;
import com.mangatl.ui.components.ImageUtils;
import com.mangatl.workflow.BulkProcessor;
import com.mangatl.workflow.CancellationToken;
import com.mangatl.workflow.IssueDetector;
import com.mangatl.workflow.PageIssue;
import com.mangatl.workflow.ReprocessResult;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * EditorScreen es la pantalla principal de edicion donde el usuario carga un
 * archivo (imagen, PDF o CBZ), ejecuta el pipeline OCR -> inpainting -> traduccion
 * sobre la pagina actual o todas las paginas, edita bloques con undo/redo,
 * tipografia, capas y mascaras de limpieza no destructiva, revisa incidencias y
 * exporta el resultado con el renderer unificado.
 * El trabajo se guarda automaticamente por proyectos para reanudarlo despues.
 */
public class EditorScreen extends BorderPane {

    // Logger para registrar acciones del editor y errores mostrados al usuario
    private static final Logger logger = LoggerFactory.getLogger(EditorScreen.class);
    // Milisegundos de espera antes de refrescar el render tras escribir en un globo
    private static final long PREVIEW_REFRESH_DELAY_MS = 150;
    // Milisegundos de espera antes de autoguardar cambios pequenos
    private static final long AUTO_SAVE_DELAY_MS = 1200;

    // Controlador de pantallas para navegar entre vistas
    private final ScreenController screenController;
    // Controlador que ejecuta el flujo de OCR, inpainting y traduccion
    private final TranslationController translationController;
    // Cliente Flask (se conserva para futuras interacciones directas)
    private final FlaskClient flaskClient;
    // Servicio para cargar y exportar archivos
    private final ExportService exportService;
    // Almacen de proyectos para guardar y reanudar el trabajo
    private final ProjectStore projectStore;

    // Proyecto activo (null hasta abrir un archivo o reanudar uno guardado)
    private Project currentProject;
    // Archivo seleccionado por el usuario (referencia para exportar con el mismo nombre)
    private File selectedFile;
    // Paginas cargadas del archivo actual
    private final List<Page> pages = new ArrayList<>();
    // Indice de la pagina mostrada actualmente
    private int currentPageIndex = -1;
    // Hay cambios pendientes de guardar en el proyecto activo
    private boolean dirty;
    // Evita ejecutar dos guardados simultaneos
    private boolean saveInProgress;
    // Guardado adicional solicitado mientras otro estaba en curso
    private boolean saveQueued;

    // Contenedor de la imagen original (izquierda)
    private final StackPane originalContainer;
    // Contenedor de la imagen traducida renderizada (centro)
    private final StackPane translatedContainer;
    // Lista de tarjetas con original y traduccion editable (panel derecho)
    private final VBox bubbleList;
    // Contador visible de globos detectados en la pagina actual
    private final Label bubbleCountLabel;
    // Pane de la imagen original para la seleccion manual de zonas
    private ImageEditorPane originalPane;
    // Pane de la imagen traducida para refrescar el render al editar
    private ImageEditorPane translatedPane;
    // Evita que los listeners reaccionen mientras se reconstruye el panel de globos
    private boolean rebuildingBubblePanel;
    // Label inferior para mostrar estado y mensajes al usuario
    private final Label statusLabel;
    // Nombre del archivo/proyecto cargado mostrado en la barra superior
    private final Label fileLabel;
    // Label con el numero de pagina actual
    private final Label pageLabel;
    // Controles de navegacion y acciones
    private final Button backButton;
    private final Button prevButton;
    private final Button nextButton;
    private final Button loadButton;
    private final Button saveButton;
    private final Button processButton;
    private final Button translateAllButton;
    private final Button manualButton;
    private final Button exportButton;
    // Indicador visual de trabajo en segundo plano
    private final ProgressIndicator busyIndicator;
    // Evita iniciar dos operaciones largas al mismo tiempo
    private boolean busy;
    // Selectores de idioma
    private final ComboBox<String> sourceCombo;
    private final ComboBox<String> targetCombo;
    // Modo de seleccion manual sobre la pagina original
    private boolean manualSelectionMode;
    // Temporizador para agrupar refrescos de vista previa al editar rapido
    private final PauseTransition previewRefreshDebounce;
    // Temporizador para autoguardar cambios pequenos del proyecto
    private final PauseTransition autoSaveDebounce;
    // Contador de version del render para descartar resultados antiguos
    private int renderGeneration;
    // Seguimiento del proceso de traduccion de todas las paginas
    private boolean translateAllRunning;
    private int translateAllProcessed;
    private int translateAllTotal;
    private int translateAllFailed;
    private CancellationToken bulkToken;

    // Historial undo/redo por pagina (se conserva al guardar y cambiar de pagina)
    private final Map<Page, CommandHistory> histories = new IdentityHashMap<>();
    // Bloque seleccionado y evitacion de reactividad al cargar propiedades
    private Bubble selectedBubble;
    private boolean updatingProperties;
    private boolean updatingLayers;
    private boolean syncingSelection;
    // Herramienta activa y estado de vista antes/despues
    private EditorTool currentTool = EditorTool.SELECT;
    private boolean showOriginalBefore;
    // Filtro de bloques e incidencias para navegacion
    private String bubbleFilter = "All";
    private final List<PageIssue> issues = new ArrayList<>();
    private int issueCursor = -1;
    private Page lastShownPage;

    // Controles de herramientas, historial, capas, incidencias y glosario
    private ComboBox<String> toolCombo;
    private ComboBox<String> filterCombo;
    private Button undoButton;
    private Button redoButton;
    private Button applyCleaningButton;
    private Button restoreOriginalButton;
    private Button beforeAfterButton;
    private Button approveButton;
    private Button issuesButton;
    private Button glossaryButton;
    private Button cancelButton;
    private Label issueLabel;
    private TextField contextField;
    private CheckBox cleaningLayerCheck;
    private CheckBox textLayerCheck;
    private CheckBox manualLayerCheck;
    // Controles del panel de propiedades tipograficas
    private Label propertiesTitle;
    private ComboBox<String> fontFamilyCombo;
    private Spinner<Integer> fontSizeSpinner;
    private TextField colorField;
    private CheckBox boldCheck;
    private CheckBox italicCheck;
    private ComboBox<String> alignCombo;
    private Spinner<Double> lineSpacingSpinner;
    private Spinner<Double> rotationSpinner;
    private Button autoFitButton;
    private Button createBlockButton;
    private Button duplicateButton;
    private Button deleteBlockButton;
    private Button retranslateButton;

    /**
     * Constructor de EditorScreen.
     * @param screenController controlador de pantallas para la navegacion
     * @param translationController controlador que orquesta OCR, inpainting y traduccion
     * @param flaskClient cliente para comunicarse con el microservidor Flask
     */
    public EditorScreen(ScreenController screenController, TranslationController translationController,
                        FlaskClient flaskClient) {
        // Guardamos las dependencias inyectadas
        this.screenController = screenController;
        this.translationController = translationController;
        this.flaskClient = flaskClient;
        this.exportService = new ExportService();
        this.projectStore = new ProjectStore();
        // Fondo general del editor
        this.getStyleClass().add("editor-root");

        // Configuracion global para valores iniciales de idioma
        AppConfig config = AppConfig.get();

        // Temporizadores reutilizables para refresco de vista previa y autoguardado
        this.previewRefreshDebounce = new PauseTransition(Duration.millis(PREVIEW_REFRESH_DELAY_MS));
        this.autoSaveDebounce = new PauseTransition(Duration.millis(AUTO_SAVE_DELAY_MS));
        this.autoSaveDebounce.setOnFinished(event -> {
            // Solo autoguardamos si no hay una operacion larga en curso
            if (this.currentProject != null && this.dirty && !this.busy && !this.saveInProgress) {
                saveProjectAsync(false);
            }
        });

        // Barra superior en tres filas para que quepa en ventanas pequenas
        VBox topBar = new VBox(8);
        topBar.getStyleClass().add("top-bar");

        // Primera fila: navegacion, archivo y acciones principales
        HBox mainRow = new HBox(8);
        mainRow.setAlignment(Pos.CENTER_LEFT);

        // Boton Back que vuelve al panel principal (guarda el proyecto antes)
        this.backButton = new Button("Back");
        this.backButton.getStyleClass().add("button-ghost");
        this.backButton.setOnAction(evt -> handleBack());

        // Marca y contexto de la pantalla
        Label markLabel = new Label("MT");
        markLabel.getStyleClass().add("brand-mark");
        Label brandLabel = new Label("MangaTL");
        brandLabel.getStyleClass().add("brand-title");
        Label titleLabel = new Label("Editor");
        titleLabel.getStyleClass().add("muted");

        // Nombre del archivo/proyecto cargado actualmente
        this.fileLabel = new Label("No project open");
        this.fileLabel.getStyleClass().add("file-name");
        this.fileLabel.setMaxWidth(140);
        this.fileLabel.setMinWidth(0);

        // Espaciador flexible para separar la marca de las acciones
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Boton para abrir un archivo de imagen, PDF o CBZ
        this.loadButton = new Button("Open");
        this.loadButton.getStyleClass().add("button-secondary");
        this.loadButton.setTooltip(new Tooltip("Open an image, PDF or CBZ file"));
        this.loadButton.setOnAction(evt -> handleOpenFile());

        // Boton para guardar explicitamente el proyecto actual
        this.saveButton = new Button("Save");
        this.saveButton.getStyleClass().add("button-secondary");
        this.saveButton.setTooltip(new Tooltip("Save this project to resume later"));
        this.saveButton.setOnAction(evt -> saveProjectAsync(true));

        // Boton para traducir todas las paginas pendientes en secuencia
        this.translateAllButton = new Button("Translate All");
        this.translateAllButton.getStyleClass().add("button-secondary");
        this.translateAllButton.setTooltip(new Tooltip(
                "Translate every pending page one by one. Pages already translated are skipped."));
        this.translateAllButton.setOnAction(evt -> handleTranslateAll());

        // Boton para traducir la pagina actual
        this.processButton = new Button("Translate Page");
        this.processButton.getStyleClass().add("button-primary");
        this.processButton.setOnAction(evt -> handleProcessPage());

        // Boton Export: guarda las paginas procesadas en un archivo
        this.exportButton = new Button("Export");
        this.exportButton.getStyleClass().add("button-success");
        this.exportButton.setOnAction(evt -> handleExport());

        mainRow.getChildren().addAll(this.backButton, markLabel, brandLabel, titleLabel, this.fileLabel, spacer,
                this.loadButton, this.saveButton, this.translateAllButton, this.processButton, this.exportButton);

        // Segunda fila: selectores de idioma origen y destino + seleccion manual
        HBox languageRow = new HBox(8);
        languageRow.setAlignment(Pos.CENTER_LEFT);

        // Selector de idioma origen: japones o coreano (valor inicial desde configuracion)
        Label fromLabel = new Label("From");
        fromLabel.getStyleClass().add("toolbar-label");
        this.sourceCombo = new ComboBox<>();
        this.sourceCombo.getItems().addAll("Japanese", "Korean");
        this.sourceCombo.setValue("ko".equals(config.getDefaultSourceLanguage()) ? "Korean" : "Japanese");

        // Flecha decorativa entre idiomas
        Label arrowLabel = new Label("->");
        arrowLabel.getStyleClass().add("toolbar-arrow");

        // Selector de idioma destino: espanol o ingles (valor inicial desde configuracion)
        Label toLabel = new Label("To");
        toLabel.getStyleClass().add("toolbar-label");
        this.targetCombo = new ComboBox<>();
        this.targetCombo.getItems().addAll("Spanish", "English");
        this.targetCombo.setValue("en".equals(config.getDefaultTargetLanguage()) ? "English" : "Spanish");

        // Los cambios de idioma actualizan el proyecto y disparan autoguardado
        this.sourceCombo.valueProperty().addListener((obs, oldValue, newValue) -> onLanguageChanged());
        this.targetCombo.valueProperty().addListener((obs, oldValue, newValue) -> onLanguageChanged());

        // Espaciador para enviar la accion manual al extremo derecho de la fila
        Region languageSpacer = new Region();
        HBox.setHgrow(languageSpacer, Priority.ALWAYS);

        // Ultimo recurso: seleccionar una zona de la pagina original que el OCR no detecto
        this.manualButton = new Button("Select Missed Text");
        this.manualButton.getStyleClass().add("button-secondary");
        this.manualButton.setTooltip(new Tooltip(
                "Last resort: drag a box over text the automatic reader missed on the original page."));
        this.manualButton.setOnAction(evt -> setManualSelectionEnabled(!this.manualSelectionMode));

        languageRow.getChildren().addAll(fromLabel, this.sourceCombo, arrowLabel,
                toLabel, this.targetCombo, languageSpacer, this.manualButton);

        // Tercera fila: herramientas de edicion, historial, limpieza y flujo
        HBox toolRow = new HBox(8);
        toolRow.setAlignment(Pos.CENTER_LEFT);
        Label toolLabel = new Label("Tool");
        toolLabel.getStyleClass().add("toolbar-label");
        this.toolCombo = new ComboBox<>();
        this.toolCombo.getItems().addAll("Select", "Add Text", "Region", "Mask Brush", "Mask Eraser", "Pan");
        this.toolCombo.setValue("Select");
        this.toolCombo.setOnAction(evt -> onToolChanged());

        this.undoButton = new Button("Undo");
        this.undoButton.getStyleClass().add("button-secondary");
        this.undoButton.setTooltip(new Tooltip("Undo the last change on this page (Ctrl+Z)"));
        this.undoButton.setOnAction(evt -> undoCurrent());

        this.redoButton = new Button("Redo");
        this.redoButton.getStyleClass().add("button-secondary");
        this.redoButton.setTooltip(new Tooltip("Redo the last undone change on this page (Ctrl+Y)"));
        this.redoButton.setOnAction(evt -> redoCurrent());

        this.applyCleaningButton = new Button("Apply Cleaning");
        this.applyCleaningButton.getStyleClass().add("button-secondary");
        this.applyCleaningButton.setTooltip(new Tooltip(
                "Regenerate the cleaned image from the original using bubbles and manual masks"));
        this.applyCleaningButton.setOnAction(evt -> {
            Page page = currentPage();
            if (page != null) {
                applyCleaningAsync(page, "Cleaning regenerated from the original image.");
            }
        });

        this.restoreOriginalButton = new Button("Restore Original");
        this.restoreOriginalButton.getStyleClass().add("button-secondary");
        this.restoreOriginalButton.setTooltip(new Tooltip(
                "Show the original image without cleaning; masks are kept for later"));
        this.restoreOriginalButton.setOnAction(evt -> handleRestoreOriginal());

        this.beforeAfterButton = new Button("Before / After");
        this.beforeAfterButton.getStyleClass().add("button-secondary");
        this.beforeAfterButton.setTooltip(new Tooltip("Toggle between the original page and the final result"));
        this.beforeAfterButton.setOnAction(evt -> toggleBeforeAfter());

        this.approveButton = new Button("Approve Page");
        this.approveButton.getStyleClass().add("button-secondary");
        this.approveButton.setOnAction(evt -> handleApprovePage());

        this.issuesButton = new Button("Next Issue");
        this.issuesButton.getStyleClass().add("button-secondary");
        this.issuesButton.setTooltip(new Tooltip("Jump to the next untranslated block or overflow"));
        this.issuesButton.setOnAction(evt -> navigateNextIssue());
        this.issueLabel = new Label("No issues");
        this.issueLabel.getStyleClass().add("muted");

        this.glossaryButton = new Button("Glossary");
        this.glossaryButton.getStyleClass().add("button-secondary");
        this.glossaryButton.setTooltip(new Tooltip("Edit project glossary terms used by translation"));
        this.glossaryButton.setOnAction(evt -> editGlossary());

        this.contextField = new TextField();
        this.contextField.setPromptText("Optional page context");
        this.contextField.setPrefWidth(170);
        this.contextField.setTooltip(new Tooltip("Limited context passed to contextual translation providers"));

        this.cancelButton = new Button("Cancel");
        this.cancelButton.getStyleClass().add("button-danger");
        this.cancelButton.setVisible(false);
        this.cancelButton.setManaged(false);
        this.cancelButton.setOnAction(evt -> cancelBulkTranslation());

        toolRow.getChildren().addAll(toolLabel, this.toolCombo, this.undoButton, this.redoButton,
                this.applyCleaningButton, this.restoreOriginalButton, this.beforeAfterButton,
                this.approveButton, this.issuesButton, this.issueLabel, this.glossaryButton,
                this.contextField, this.cancelButton);

        topBar.getChildren().addAll(mainRow, languageRow, toolRow);

        // Contenedores de las dos vistas de imagen y del panel de globos
        this.originalContainer = createImageContainer();
        this.translatedContainer = createImageContainer();
        this.bubbleList = new VBox(10);
        this.bubbleList.getStyleClass().add("bubble-list");
        this.bubbleCountLabel = new Label("0");
        this.bubbleCountLabel.getStyleClass().add("count-badge");

        // Columna izquierda: pagina original sin modificar
        VBox originalColumn = createImageColumn("Original", "Source page", this.originalContainer);
        // Columna central: render final de la traduccion (mismo resultado que la exportacion)
        VBox translatedColumn = createImageColumn("Translated", "Rendered preview - double-click a bubble to edit",
                this.translatedContainer);

        // Panel derecho con propiedades, capas, filtro y lista de globos
        VBox propertiesPanel = buildPropertiesPanel();
        VBox layerPanel = buildLayerPanel();
        HBox filterRow = buildFilterRow();
        VBox sidebarContent = new VBox(10, propertiesPanel, layerPanel, filterRow, this.bubbleList);
        sidebarContent.setPadding(new Insets(8));
        ScrollPane bubbleScroll = new ScrollPane(sidebarContent);
        bubbleScroll.setFitToWidth(true);
        bubbleScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        bubbleScroll.setPannable(true);
        VBox.setVgrow(bubbleScroll, Priority.ALWAYS);

        // Encabezado del panel lateral con titulo, contador y ayuda breve
        Label sidebarTitle = new Label("Bubbles");
        sidebarTitle.getStyleClass().add("sidebar-title");
        HBox sidebarTitleRow = new HBox(8, sidebarTitle, this.bubbleCountLabel);
        sidebarTitleRow.setAlignment(Pos.CENTER_LEFT);
        Label sidebarHint = new Label("Original text and editable translation per bubble.");
        sidebarHint.getStyleClass().add("column-hint");
        sidebarHint.setWrapText(true);
        VBox sidebarHeader = new VBox(3, sidebarTitleRow, sidebarHint);
        sidebarHeader.getStyleClass().add("sidebar-header");

        // Contenedor lateral con lista de globos (se encoge si la ventana es estrecha)
        VBox sidebar = new VBox(sidebarHeader, bubbleScroll);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(390);
        sidebar.setMinWidth(300);
        sidebar.setMaxHeight(Double.MAX_VALUE);

        // Distribuimos las dos imagenes a partes iguales y el panel a la derecha
        HBox workspace = new HBox(12, originalColumn, translatedColumn, sidebar);
        workspace.getStyleClass().add("editor-workspace");
        workspace.setPadding(new Insets(12));
        HBox.setHgrow(originalColumn, Priority.ALWAYS);
        HBox.setHgrow(translatedColumn, Priority.ALWAYS);

        // Controles de navegacion entre paginas en la barra inferior
        this.prevButton = new Button("<");
        this.prevButton.getStyleClass().add("button-icon");
        this.prevButton.setTooltip(new Tooltip("Previous page"));
        this.prevButton.setOnAction(evt -> {
            if (currentPageIndex > 0 && !busy) {
                currentPageIndex--;
                syncProjectPageIndex();
                showCurrentPage();
            }
        });
        this.pageLabel = new Label("- / -");
        this.pageLabel.getStyleClass().add("page-indicator");
        this.nextButton = new Button(">");
        this.nextButton.getStyleClass().add("button-icon");
        this.nextButton.setTooltip(new Tooltip("Next page"));
        this.nextButton.setOnAction(evt -> {
            if (currentPageIndex >= 0 && currentPageIndex < pages.size() - 1 && !busy) {
                currentPageIndex++;
                syncProjectPageIndex();
                showCurrentPage();
            }
        });
        HBox navigationBox = new HBox(6, this.prevButton, this.pageLabel, this.nextButton);
        navigationBox.setAlignment(Pos.CENTER_RIGHT);

        // Barra inferior con mensajes de estado y navegacion de paginas
        Label statusDot = new Label("*");
        statusDot.getStyleClass().add("status-dot");
        this.statusLabel = new Label("Open an image, PDF or CBZ to start a new project");
        this.statusLabel.getStyleClass().add("status-text");
        this.statusLabel.setMaxWidth(Double.MAX_VALUE);
        this.statusLabel.setMinWidth(0);
        HBox.setHgrow(this.statusLabel, Priority.ALWAYS);
        // Indicador discreto de actividad para operaciones largas
        this.busyIndicator = new ProgressIndicator();
        this.busyIndicator.getStyleClass().add("busy-indicator");
        this.busyIndicator.setPrefSize(16, 16);
        this.busyIndicator.setMaxSize(16, 16);
        this.busyIndicator.setMinSize(16, 16);
        this.busyIndicator.setVisible(false);
        this.busyIndicator.setManaged(false);
        HBox statusBar = new HBox(8, statusDot, this.statusLabel, this.busyIndicator, navigationBox);
        statusBar.getStyleClass().add("status-bar");
        statusBar.setAlignment(Pos.CENTER_LEFT);
        statusBar.setPadding(new Insets(7, 16, 7, 16));

        // Atajos de teclado globales para undo/redo por pagina
        this.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (!event.isControlDown() || busy) {
                return;
            }
            if (this.getScene() != null && this.getScene().getFocusOwner() instanceof TextInputControl) {
                return;
            }
            if (event.getCode() == KeyCode.Z && !event.isShiftDown()) {
                undoCurrent();
                event.consume();
            } else if (event.getCode() == KeyCode.Y || (event.getCode() == KeyCode.Z && event.isShiftDown())) {
                redoCurrent();
                event.consume();
            }
        });

        // Deshabilitamos las acciones hasta que haya un documento cargado
        updateControls();

        // Asignamos las regiones del BorderPane
        this.setTop(topBar);
        this.setCenter(workspace);
        this.setBottom(statusBar);
        BorderPane.setAlignment(statusBar, Pos.CENTER);
    }

    /**
     * Construye el panel de propiedades tipograficas del bloque seleccionado.
     * @return VBox con los controles
     */
    private VBox buildPropertiesPanel() {
        Label title = new Label("Properties");
        title.getStyleClass().add("sidebar-title");
        this.propertiesTitle = new Label("No block selected");
        this.propertiesTitle.getStyleClass().add("muted");
        this.propertiesTitle.setWrapText(true);

        this.fontFamilyCombo = new ComboBox<>();
        this.fontFamilyCombo.setPrefWidth(150);
        List<String> families = Font.getFamilies();
        if (families == null || families.isEmpty()) {
            this.fontFamilyCombo.getItems().add("Dialog");
        } else {
            this.fontFamilyCombo.getItems().addAll(families);
        }
        this.fontFamilyCombo.setValue("Dialog");

        this.fontSizeSpinner = new Spinner<>(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 160, 0, 1));
        this.fontSizeSpinner.setPrefWidth(85);
        this.fontSizeSpinner.setTooltip(new Tooltip("Font size in points (0 = auto fit)"));

        this.colorField = new TextField("#000000");
        this.colorField.setPrefWidth(90);
        this.colorField.setTooltip(new Tooltip("Text color in #RRGGBB format"));

        this.boldCheck = new CheckBox("Bold");
        this.italicCheck = new CheckBox("Italic");

        this.alignCombo = new ComboBox<>();
        this.alignCombo.getItems().addAll("center", "left", "right");
        this.alignCombo.setValue("center");

        this.lineSpacingSpinner = new Spinner<>(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0.8, 2.5, 1.0, 0.05));
        this.lineSpacingSpinner.setPrefWidth(85);
        this.lineSpacingSpinner.setTooltip(new Tooltip("Line spacing multiplier"));

        this.rotationSpinner = new Spinner<>(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(-180.0, 180.0, 0.0, 1.0));
        this.rotationSpinner.setPrefWidth(85);
        this.rotationSpinner.setTooltip(new Tooltip("Rotation in degrees around the box center"));

        this.autoFitButton = new Button("Auto Fit");
        this.autoFitButton.getStyleClass().add("button-secondary");
        this.autoFitButton.setOnAction(evt -> {
            if (selectedBubble != null && !updatingProperties) {
                this.updatingProperties = true;
                this.fontSizeSpinner.getValueFactory().setValue(0);
                this.updatingProperties = false;
                applyStyleChange();
            }
        });

        this.createBlockButton = new Button("Add Block");
        this.createBlockButton.getStyleClass().add("button-secondary");
        this.createBlockButton.setOnAction(evt -> handleCreateDefaultBlock());

        this.duplicateButton = new Button("Duplicate");
        this.duplicateButton.getStyleClass().add("button-secondary");
        this.duplicateButton.setOnAction(evt -> handleDuplicateSelected());

        this.deleteBlockButton = new Button("Delete");
        this.deleteBlockButton.getStyleClass().add("button-secondary");
        this.deleteBlockButton.setOnAction(evt -> handleDeleteSelected());

        this.retranslateButton = new Button("Retranslate");
        this.retranslateButton.getStyleClass().add("button-secondary");
        this.retranslateButton.setOnAction(evt -> handleRetranslateSelected());

        // Listeners de cambio de estilo (todos comprueban updatingProperties)
        this.fontFamilyCombo.valueProperty().addListener((obs, oldV, newV) -> applyStyleChange());
        this.fontSizeSpinner.valueProperty().addListener((obs, oldV, newV) -> applyStyleChange());
        this.colorField.setOnAction(evt -> applyStyleChange());
        this.colorField.focusedProperty().addListener((obs, was, now) -> {
            if (was && !now) {
                applyStyleChange();
            }
        });
        this.boldCheck.selectedProperty().addListener((obs, oldV, newV) -> applyStyleChange());
        this.italicCheck.selectedProperty().addListener((obs, oldV, newV) -> applyStyleChange());
        this.alignCombo.valueProperty().addListener((obs, oldV, newV) -> applyStyleChange());
        this.lineSpacingSpinner.valueProperty().addListener((obs, oldV, newV) -> applyStyleChange());
        this.rotationSpinner.valueProperty().addListener((obs, oldV, newV) -> applyStyleChange());

        HBox row1 = new HBox(6, new Label("Font"), this.fontFamilyCombo, this.fontSizeSpinner);
        row1.setAlignment(Pos.CENTER_LEFT);
        HBox row2 = new HBox(6, new Label("Color"), this.colorField, this.boldCheck, this.italicCheck);
        row2.setAlignment(Pos.CENTER_LEFT);
        HBox row3 = new HBox(6, new Label("Align"), this.alignCombo, new Label("Spacing"),
                this.lineSpacingSpinner);
        row3.setAlignment(Pos.CENTER_LEFT);
        HBox row4 = new HBox(6, new Label("Rotation"), this.rotationSpinner, this.autoFitButton);
        row4.setAlignment(Pos.CENTER_LEFT);
        HBox row5 = new HBox(6, this.createBlockButton, this.duplicateButton, this.deleteBlockButton);
        row5.setAlignment(Pos.CENTER_LEFT);
        HBox row6 = new HBox(6, this.retranslateButton);
        row6.setAlignment(Pos.CENTER_LEFT);

        VBox panel = new VBox(6, title, this.propertiesTitle, row1, row2, row3, row4, row5, row6);
        panel.getStyleClass().add("properties-panel");
        panel.setPadding(new Insets(8));
        return panel;
    }

    /**
     * Construye los controles de visibilidad de capas.
     * @return VBox con las casillas
     */
    private VBox buildLayerPanel() {
        Label title = new Label("Layers");
        title.getStyleClass().add("sidebar-title");
        this.cleaningLayerCheck = new CheckBox("Cleaning");
        this.cleaningLayerCheck.setSelected(true);
        this.cleaningLayerCheck.setOnAction(evt -> onLayerToggled(Layer.Type.CLEANING,
                this.cleaningLayerCheck.isSelected()));
        this.textLayerCheck = new CheckBox("Text");
        this.textLayerCheck.setSelected(true);
        this.textLayerCheck.setOnAction(evt -> onLayerToggled(Layer.Type.TEXT,
                this.textLayerCheck.isSelected()));
        this.manualLayerCheck = new CheckBox("Manual");
        this.manualLayerCheck.setSelected(true);
        this.manualLayerCheck.setOnAction(evt -> onLayerToggled(Layer.Type.MANUAL,
                this.manualLayerCheck.isSelected()));
        HBox row = new HBox(10, this.cleaningLayerCheck, this.textLayerCheck, this.manualLayerCheck);
        row.setAlignment(Pos.CENTER_LEFT);
        VBox panel = new VBox(4, title, row);
        panel.setPadding(new Insets(4, 8, 4, 8));
        return panel;
    }

    /**
     * Construye la fila de filtro de bloques.
     * @return HBox con etiqueta y selector
     */
    private HBox buildFilterRow() {
        Label label = new Label("Show");
        label.getStyleClass().add("toolbar-label");
        this.filterCombo = new ComboBox<>();
        this.filterCombo.getItems().addAll("All", "Untranslated", "Translated", "Edited", "Manual", "Overflow");
        this.filterCombo.setValue("All");
        this.filterCombo.setOnAction(evt -> {
            String value = this.filterCombo.getValue();
            this.bubbleFilter = value == null ? "All" : value;
            rebuildBubblePanel(currentPage());
        });
        HBox row = new HBox(6, label, this.filterCombo);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(0, 8, 0, 8));
        return row;
    }

    /**
     * Crea un contenedor de imagen que se adapta al espacio disponible.
     * @return StackPane configurado para centrar y escalar la imagen
     */
    private StackPane createImageContainer() {
        // El contenedor debe poder encogerse sin imponer el tamano original de la imagen
        StackPane container = new StackPane();
        container.setMinSize(0, 0);
        container.setPrefSize(0, 0);
        container.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        container.setAlignment(Pos.CENTER);
        container.getStyleClass().add("image-canvas");
        return container;
    }

    /**
     * Crea una tarjeta con encabezado y contenedor de imagen escalable.
     * @param title titulo visible de la columna
     * @param hint texto de ayuda bajo el titulo
     * @param container contenedor donde se mostrara la imagen
     * @return VBox de la columna
     */
    private VBox createImageColumn(String title, String hint, StackPane container) {
        // Encabezado para distinguir original y traduccion
        Label header = new Label(title);
        header.getStyleClass().add("column-title");
        Label hintLabel = new Label(hint);
        hintLabel.getStyleClass().add("column-hint");
        VBox headerBox = new VBox(1, header, hintLabel);
        HBox headerBar = new HBox(headerBox);
        headerBar.getStyleClass().add("image-card-header");
        headerBar.setAlignment(Pos.CENTER_LEFT);

        // Tarjeta que agrupa el encabezado y la imagen
        VBox card = new VBox(headerBar, container);
        card.getStyleClass().add("image-card");
        card.setMinWidth(0);
        card.setPrefWidth(100);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setMaxHeight(Double.MAX_VALUE);
        // La imagen ocupa todo el alto restante de la tarjeta
        VBox.setVgrow(container, Priority.ALWAYS);
        return card;
    }

    /**
     * Abre el dialogo de seleccion y carga las paginas del archivo elegido.
     * La lectura se hace en segundo plano para que la ventana siga respondiendo.
     */
    private void handleOpenFile() {
        // No abrimos otro archivo mientras hay una operacion en curso
        if (busy) {
            return;
        }
        // Configuramos el FileChooser con los formatos soportados
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open manga file");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Manga files", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif", "*.pdf", "*.cbz"),
                new FileChooser.ExtensionFilter("All files", "*.*")
        );
        File file = chooser.showOpenDialog(this.getScene() != null ? this.getScene().getWindow() : null);
        if (file == null) {
            return;
        }

        // Guardamos el proyecto anterior si tenia cambios antes de cambiar de archivo
        if (this.currentProject != null && this.dirty) {
            saveProjectAsync(false);
        }
        // Bloqueamos acciones mientras se lee el archivo
        setBusy(true, "Opening " + file.getName() + "...");
        Task<List<BufferedImage>> task = new Task<>() {
            @Override
            protected List<BufferedImage> call() throws Exception {
                // La lectura de PDF/CBZ puede tardar y se ejecuta fuera del hilo de UI
                return exportService.loadPages(file);
            }
        };
        task.setOnSucceeded(event -> {
            List<BufferedImage> loaded = task.getValue();
            this.selectedFile = file;
            this.pages.clear();
            for (int i = 0; i < loaded.size(); i++) {
                this.pages.add(new Page(i, loaded.get(i)));
            }
            // Creamos un proyecto nuevo asociado al archivo cargado
            Project project = new Project(file.getName(), file.getName(),
                    file.getAbsolutePath(), this.pages);
            project.setSourceLanguage(currentSourceCode());
            project.setTargetLanguage(currentTargetCode());
            project.setCurrentPageIndex(0);
            this.currentProject = project;
            this.currentPageIndex = 0;
            this.dirty = true;
            this.histories.clear();
            this.issues.clear();
            this.selectedBubble = null;
            this.issueCursor = -1;
            // Restauramos los controles antes de mostrar la pagina
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("Loaded " + pages.size() + " page(s) from " + file.getName()
                    + ". Project autosaves as you work.");
            logger.info("Archivo cargado en el editor: {} ({} paginas)", file.getName(), pages.size());
            // Guardamos el proyecto recien creado en segundo plano
            saveProjectAsync(false);
        });
        task.setOnFailed(event -> {
            setBusy(false, null);
            Throwable error = task.getException();
            logger.error("Error al cargar {}: {}", file.getName(),
                    error == null ? "error desconocido" : error.getMessage(), error);
            statusLabel.setText("We couldn't open this file. Try another image, PDF, or CBZ file.");
        });
        startDaemon(task, "open-file");
    }

    /**
     * Carga un proyecto guardado en segundo plano y lo abre en el editor.
     * @param projectId identificador del proyecto a reanudar
     */
    public void loadProjectAsync(String projectId) {
        // Validamos el identificador antes de lanzar la carga
        if (projectId == null || projectId.trim().isEmpty()) {
            return;
        }
        setBusy(true, "Loading saved project...");
        Task<Project> task = new Task<>() {
            @Override
            protected Project call() throws Exception {
                return EditorScreen.this.projectStore.load(projectId);
            }
        };
        task.setOnSucceeded(event -> {
            Project project = task.getValue();
            this.currentProject = project;
            this.pages.clear();
            this.pages.addAll(project.getPages());
            this.histories.clear();
            this.issues.clear();
            this.selectedBubble = null;
            this.issueCursor = -1;
            // Restauramos idiomas y pagina actual del proyecto
            String source = project.getSourceLanguage();
            this.sourceCombo.setValue("ko".equalsIgnoreCase(source) ? "Korean" : "Japanese");
            String target = project.getTargetLanguage();
            this.targetCombo.setValue("en".equalsIgnoreCase(target) ? "English" : "Spanish");
            this.currentPageIndex = Math.max(0, Math.min(project.getCurrentPageIndex(),
                    Math.max(0, this.pages.size() - 1)));
            String sourcePath = project.getSourcePath();
            if (sourcePath != null && !sourcePath.isEmpty()) {
                this.selectedFile = new File(sourcePath);
            } else {
                String sourceName = project.getSourceFileName();
                this.selectedFile = sourceName != null && !sourceName.isEmpty()
                        ? new File(sourceName) : null;
            }
            // Mostramos el nombre del proyecto en la barra superior
            this.fileLabel.setText(project.getName());
            if (this.selectedFile != null) {
                Tooltip.install(this.fileLabel, new Tooltip(this.selectedFile.getAbsolutePath()));
            }
            this.dirty = false;
            setBusy(false, null);
            showCurrentPage();
            int translated = countTranslatedPages();
            statusLabel.setText("Resumed \"" + project.getName() + "\": " + translated + " of "
                    + pages.size() + " page(s) translated.");
            logger.info("Proyecto reanudado: {} ({} paginas)", project.getName(), pages.size());
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al cargar el proyecto {}: {}", projectId,
                    error == null ? "error desconocido" : error.getMessage(), error);
            setBusy(false, null);
            statusLabel.setText("We couldn't open this project. The saved files may be missing or damaged.");
        });
        startDaemon(task, "load-project");
    }

    /**
     * Muestra en los contenedores la pagina actual con su render y panel lateral.
     */
    private void showCurrentPage() {
        // Limpiamos los contenedores si no hay paginas
        if (currentPageIndex < 0 || currentPageIndex >= pages.size()) {
            originalContainer.getChildren().clear();
            translatedContainer.getChildren().clear();
            originalPane = null;
            translatedPane = null;
            selectedBubble = null;
            loadProperties(null);
            rebuildBubblePanel(null);
            updateControls();
            return;
        }
        Page page = pages.get(currentPageIndex);
        if (lastShownPage != page) {
            selectedBubble = null;
            showOriginalBefore = false;
            if (beforeAfterButton != null) {
                beforeAfterButton.setText("Before / After");
            }
        }
        lastShownPage = page;
        if (selectedBubble != null && !page.getBubbles().contains(selectedBubble)) {
            selectedBubble = null;
        }
        // Mantenemos el documento sincronizado con los globos sin perder capas ni mascaras
        page.syncDocumentToBubbles(currentSourceCode(), currentTargetCode());
        // Convertimos la imagen original AWT a JavaFX
        Image fxOriginal = ImageUtils.toFxImage(page.getOriginalImage());
        BufferedImage baseDisplay = page.getDisplayImage();
        Image fxBase = ImageUtils.toFxImage(baseDisplay);
        if (fxOriginal == null || fxBase == null) {
            originalContainer.getChildren().clear();
            translatedContainer.getChildren().clear();
            originalPane = null;
            translatedPane = null;
            statusLabel.setText("This page could not be displayed.");
            updateControls();
            return;
        }
        final Page shownPage = page;

        // Callback legado (las ediciones reales pasan por comandos mediante textEditHandler)
        Consumer<Bubble> onEdit = bubble -> {
            // Sin accion: BubbleOverlay usa el manejador de comandos cuando existe
        };

        // Imagen original a la izquierda: admite seleccion manual de zonas
        ImageEditorPane original = new ImageEditorPane(fxOriginal, List.of(), null);
        original.bindSize(originalContainer);
        original.setRegionSelectionListener(this::handleManualRegion);
        original.setSelectionEnabled(this.manualSelectionMode && !this.busy);
        this.originalPane = original;
        originalContainer.getChildren().setAll(original);

        // Imagen traducida en el centro: render final + areas transparentes para doble clic
        ImageEditorPane translated = new ImageEditorPane(fxBase, page.getBubbles(), onEdit, true);
        translated.bindSize(translatedContainer);
        translated.setTextEditHandler((bubble, newText) -> applyTextEdit(shownPage, bubble, newText));
        translated.setBubbleSelectionListener(bubble -> {
            if (syncingSelection) {
                return;
            }
            selectedBubble = bubble;
            loadProperties(bubble);
            updateControls();
        });
        translated.setElementGestureListener(new ImageEditorPane.ElementGestureListener() {
            @Override
            public void onBubbleMoved(Bubble bubble, int oldX, int oldY, int newX, int newY) {
                if (oldX == newX && oldY == newY) {
                    return;
                }
                executeCommand(shownPage, new MoveElementCommand(bubble, oldX, oldY, newX, newY));
                markPageEdited(shownPage, bubble);
                statusLabel.setText("Block moved.");
            }

            @Override
            public void onBubbleResized(Bubble bubble, int oldX, int oldY, int oldWidth, int oldHeight,
                                        int newX, int newY, int newWidth, int newHeight) {
                if (oldX == newX && oldY == newY && oldWidth == newWidth && oldHeight == newHeight) {
                    return;
                }
                executeCommand(shownPage, new ResizeElementCommand(bubble, oldX, oldY, oldWidth, oldHeight,
                        newX, newY, newWidth, newHeight));
                markPageEdited(shownPage, bubble);
                statusLabel.setText("Block resized.");
            }
        });
        translated.setTextBlockCreationListener((x, y, w, h) ->
                handleCreateTextBlock(shownPage, x, y, w, h));
        translated.setMaskStrokeListener((points, radius, erase) ->
                handleMaskStroke(shownPage, points, radius, erase));
        translated.setRegionSelectionListener((x, y, w, h) -> handleManualRegion(x, y, w, h));
        translated.setEditorTool(currentTool);
        this.translatedPane = translated;
        translatedContainer.getChildren().setAll(translated);
        if (selectedBubble != null) {
            syncingSelection = true;
            try {
                translated.selectBubble(selectedBubble);
            } finally {
                syncingSelection = false;
            }
        }

        // Sincronizamos capas, propiedades y panel de globos
        syncLayerChecks(page);
        loadProperties(selectedBubble);
        rebuildBubblePanel(page);
        refreshIssues();
        updateControls();

        // Renderizamos la vista previa final en segundo plano (mismo renderer que exporta)
        refreshRenderedPreview(page);
    }

    /**
     * Programa un refresco del render final tras una edicion para no rehacerlo en cada tecla.
     * @param page pagina modificada
     */
    private void schedulePreviewRefresh(Page page) {
        // Reiniciamos el temporizador para agrupar rafagas de cambios
        this.previewRefreshDebounce.stop();
        this.previewRefreshDebounce.setOnFinished(event -> {
            if (page == currentPage()) {
                refreshRenderedPreview(page);
            }
        });
        this.previewRefreshDebounce.playFromStart();
    }

    /**
     * Crea una copia ligera de la pagina para renderizar de forma segura en segundo plano.
     * @param page pagina original
     * @return copia con documento y globos independientes
     */
    private static Page snapshotForRender(Page page) {
        Page copy = new Page(page.getIndex(), page.getOriginalImage());
        copy.setCleanedImage(page.getCleanedImage());
        copy.setDocumentWithoutSync(page.getDocument().copy());
        List<Bubble> bubblesCopy = new ArrayList<>();
        for (Bubble bubble : page.getBubbles()) {
            if (bubble != null) {
                bubblesCopy.add(bubble.copy());
            }
        }
        copy.setBubbles(bubblesCopy);
        return copy;
    }

    /**
     * Recalcula la imagen renderizada de la pagina en segundo plano y actualiza la vista.
     * @param page pagina a renderizar
     */
    private void refreshRenderedPreview(Page page) {
        if (page == null) {
            return;
        }
        // Cada refresco invalida los renders anteriores aun en curso
        final int generation = ++this.renderGeneration;
        final boolean before = this.showOriginalBefore;
        final Page snapshot = snapshotForRender(page);
        Task<BufferedImage> task = new Task<>() {
            @Override
            protected BufferedImage call() {
                if (before) {
                    return snapshot.getOriginalImage();
                }
                return PageRenderer.renderPage(snapshot);
            }
        };
        task.setOnSucceeded(event -> {
            // Descartamos resultados antiguos o de paginas que ya no estan visibles
            if (generation != renderGeneration || page != currentPage()) {
                return;
            }
            Image fx = ImageUtils.toFxImage(task.getValue());
            if (fx != null && translatedPane != null) {
                translatedPane.updateImage(fx);
            }
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al renderizar la vista previa: {}",
                    error == null ? "error desconocido" : error.getMessage(), error);
        });
        startDaemon(task, "preview-render");
    }

    /**
     * Devuelve la pagina visible actualmente o null si no hay ninguna.
     * @return pagina actual
     */
    private Page currentPage() {
        // Validamos el indice para evitar accesos fuera de rango
        if (currentPageIndex < 0 || currentPageIndex >= pages.size()) {
            return null;
        }
        return pages.get(currentPageIndex);
    }

    /**
     * Obtiene o crea el historial de comandos de una pagina.
     * @param page pagina
     * @return historial asociado
     */
    private CommandHistory historyFor(Page page) {
        return histories.computeIfAbsent(page, key -> new CommandHistory());
    }

    /**
     * Ejecuta un comando en el historial de la pagina.
     * @param page pagina activa
     * @param command comando a ejecutar
     */
    private void executeCommand(Page page, EditorCommand command) {
        if (page == null || command == null) {
            return;
        }
        historyFor(page).execute(command);
    }

    /**
     * Marca la pagina como editada manualmente y refresca vista, incidencias y controles.
     * @param page pagina modificada
     * @param bubble bloque afectado (puede ser null)
     */
    private void markPageEdited(Page page, Bubble bubble) {
        if (page == null) {
            return;
        }
        page.setState(PageState.EDITED);
        page.getMetadata().setState(WorkflowStage.MANUAL_EDITED.name());
        page.getMetadata().setTimestamp(System.currentTimeMillis());
        if (bubble != null) {
            bubble.setState(BlockState.MANUAL_EDITED);
        }
        markDirty();
        if (page == currentPage()) {
            schedulePreviewRefresh(page);
        }
        refreshIssues();
        updateControls();
    }

    /**
     * Aplica una edicion de texto de un globo mediante comando reversible.
     * @param page pagina activa
     * @param bubble globo
     * @param newText texto nuevo
     */
    private void applyTextEdit(Page page, Bubble bubble, String newText) {
        if (busy || page == null || bubble == null) {
            return;
        }
        String oldText = bubble.getTranslatedText();
        boolean oldEdited = bubble.isEditedByUser();
        String safeNew = newText == null ? "" : newText;
        if (Objects.equals(oldText, safeNew)) {
            if (translatedPane != null) {
                translatedPane.refreshBubble(bubble);
            }
            return;
        }
        // El comando se ejecuta y actualiza el texto/flag de edicion manual
        executeCommand(page, new EditTextCommand(bubble, oldText, safeNew, oldEdited, true));
        markPageEdited(page, bubble);
        rebuildBubblePanel(page);
        statusLabel.setText("Bubble updated.");
    }

    /**
     * Aplica los controles de tipografia al bloque seleccionado como comando.
     */
    private void applyStyleChange() {
        if (updatingProperties) {
            return;
        }
        Page page = currentPage();
        Bubble bubble = selectedBubble;
        if (page == null || bubble == null || busy) {
            return;
        }
        TextStyle oldStyle = bubble.getStyle() != null ? bubble.getStyle().copy() : new TextStyle();
        TextStyle newStyle = buildStyleFromProperties(bubble);
        if (sameStyle(oldStyle, newStyle)) {
            return;
        }
        executeCommand(page, new ChangeTextStyleCommand(bubble, oldStyle, newStyle));
        markPageEdited(page, bubble);
        loadProperties(bubble);
        statusLabel.setText("Text style updated.");
    }

    /**
     * Construye un TextStyle con los valores actuales del panel de propiedades.
     * @param bubble bloque de referencia
     * @return estilo nuevo
     */
    private TextStyle buildStyleFromProperties(Bubble bubble) {
        TextStyle style = bubble.getStyle() != null ? bubble.getStyle().copy() : new TextStyle();
        if (fontFamilyCombo.getValue() != null && !fontFamilyCombo.getValue().trim().isEmpty()) {
            style.setFontFamily(fontFamilyCombo.getValue());
        }
        Integer size = fontSizeSpinner.getValue();
        style.setFontSize(size == null ? 0 : size);
        style.setColor(colorField.getText());
        style.setBold(boldCheck.isSelected());
        style.setItalic(italicCheck.isSelected());
        if (alignCombo.getValue() != null) {
            style.setHorizontalAlignment(alignCombo.getValue());
        }
        Double spacing = lineSpacingSpinner.getValue();
        if (spacing != null) {
            style.setLineSpacing(spacing);
        }
        Double rotation = rotationSpinner.getValue();
        if (rotation != null) {
            style.setRotation(rotation);
        }
        return style;
    }

    /**
     * Compara dos estilos tipograficos campo a campo.
     * @param a primer estilo
     * @param b segundo estilo
     * @return true si son equivalentes
     */
    private static boolean sameStyle(TextStyle a, TextStyle b) {
        if (a == null || b == null) {
            return a == b;
        }
        return Objects.equals(a.getFontFamily(), b.getFontFamily())
                && a.getFontSize() == b.getFontSize()
                && Objects.equals(a.getColor(), b.getColor())
                && a.isBold() == b.isBold()
                && a.isItalic() == b.isItalic()
                && Objects.equals(a.getHorizontalAlignment(), b.getHorizontalAlignment())
                && Objects.equals(a.getVerticalAlignment(), b.getVerticalAlignment())
                && Double.compare(a.getLineSpacing(), b.getLineSpacing()) == 0
                && Double.compare(a.getLetterSpacing(), b.getLetterSpacing()) == 0
                && a.getPadding() == b.getPadding()
                && Double.compare(a.getRotation(), b.getRotation()) == 0;
    }

    /**
     * Carga los controles de propiedades desde un bloque o los deshabilita si es null.
     * @param bubble bloque seleccionado
     */
    private void loadProperties(Bubble bubble) {
        updatingProperties = true;
        try {
            if (bubble == null) {
                propertiesTitle.setText("No block selected");
                return;
            }
            String id = bubble.getId() != null && !bubble.getId().isEmpty() ? bubble.getId() : "(no id)";
            propertiesTitle.setText("Block " + id);
            TextStyle style = bubble.getStyle() != null ? bubble.getStyle() : new TextStyle();
            if (!fontFamilyCombo.getItems().contains(style.getFontFamily())) {
                fontFamilyCombo.getItems().add(style.getFontFamily());
            }
            fontFamilyCombo.setValue(style.getFontFamily());
            fontSizeSpinner.getValueFactory().setValue(Math.max(0, style.getFontSize()));
            colorField.setText(style.getColor() != null ? style.getColor() : "#000000");
            boldCheck.setSelected(style.isBold());
            italicCheck.setSelected(style.isItalic());
            alignCombo.setValue(style.getHorizontalAlignment() != null
                    ? style.getHorizontalAlignment() : "center");
            lineSpacingSpinner.getValueFactory().setValue(style.getLineSpacing());
            rotationSpinner.getValueFactory().setValue(style.getRotation());
        } finally {
            updatingProperties = false;
        }
        updateControls();
    }

    /**
     * Sincroniza las casillas de visibilidad de capas con el documento actual.
     * @param page pagina mostrada (puede ser null)
     */
    private void syncLayerChecks(Page page) {
        updatingLayers = true;
        try {
            boolean cleaning = page == null || page.getDocument().isLayerVisible(Layer.Type.CLEANING);
            boolean text = page == null || page.getDocument().isLayerVisible(Layer.Type.TEXT);
            boolean manual = page == null || page.getDocument().isLayerVisible(Layer.Type.MANUAL);
            cleaningLayerCheck.setSelected(cleaning);
            textLayerCheck.setSelected(text);
            manualLayerCheck.setSelected(manual);
        } finally {
            updatingLayers = false;
        }
    }

    /**
     * Aplica un cambio de visibilidad de capa mediante comando reversible.
     * @param type tipo de capa
     * @param visible nueva visibilidad
     */
    private void onLayerToggled(Layer.Type type, boolean visible) {
        if (updatingLayers) {
            return;
        }
        Page page = currentPage();
        if (page == null || busy) {
            syncLayerChecks(page);
            return;
        }
        executeCommand(page, new ToggleLayerVisibilityCommand(page.getDocument(), type, visible));
        markPageEdited(page, null);
        statusLabel.setText(type + " layer " + (visible ? "shown" : "hidden") + ".");
    }

    /**
     * Indica si un globo cumple el filtro activo del panel lateral.
     * @param bubble globo a evaluar
     * @return true si debe mostrarse
     */
    private boolean matchesFilter(Bubble bubble) {
        if (bubble == null) {
            return false;
        }
        String filter = bubbleFilter == null ? "All" : bubbleFilter;
        switch (filter) {
            case "Untranslated":
                return bubble.getTranslatedText() == null || bubble.getTranslatedText().trim().isEmpty();
            case "Translated":
                return bubble.getTranslatedText() != null && !bubble.getTranslatedText().trim().isEmpty();
            case "Edited":
                return bubble.isEditedByUser();
            case "Manual":
                return bubble.isManual();
            case "Overflow":
                return IssueDetector.overflows(bubble.getTranslatedText(), bubble.getWidth(),
                        bubble.getHeight(), bubble.getStyle());
            default:
                return true;
        }
    }

    /**
     * Reconstruye el panel derecho con un bloque por cada globo detectado.
     * @param page pagina cuyos globos se muestran y editan (null si no hay pagina)
     */
    private void rebuildBubblePanel(Page page) {
        // Marcamos la reconstruccion para ignorar cambios temporales de los campos
        rebuildingBubblePanel = true;
        try {
            bubbleList.getChildren().clear();
            int count = page != null ? page.getBubbles().size() : 0;
            bubbleCountLabel.setText(String.valueOf(count));
            if (count == 0) {
                // Estado vacio profesional cuando aun no hay globos detectados
                showBubblePlaceholder("No dialogue yet",
                        "Translate the page to see the original text and its translation here. "
                                + "If text is missed, use Select Missed Text and drag over it on the original page.");
                return;
            }
            int shown = 0;
            int index = 0;
            for (Bubble bubble : page.getBubbles()) {
                index++;
                if (!matchesFilter(bubble)) {
                    continue;
                }
                shown++;
                final Bubble currentBubble = bubble;
                // Tarjeta visual para cada globo
                VBox card = new VBox(8);
                card.getStyleClass().add("bubble-card");

                // Cabecera de la tarjeta con indice y marcas de edicion/manual
                Label indexBadge = new Label("#" + index);
                indexBadge.getStyleClass().add("bubble-index");
                Label manualBadge = new Label("MANUAL");
                manualBadge.getStyleClass().add("edited-badge");
                manualBadge.setVisible(bubble.isManual());
                manualBadge.setManaged(bubble.isManual());
                Label editedBadge = new Label("EDITED");
                editedBadge.getStyleClass().add("edited-badge");
                editedBadge.setVisible(bubble.isEditedByUser());
                editedBadge.setManaged(bubble.isEditedByUser());
                Region cardSpacer = new Region();
                HBox.setHgrow(cardSpacer, Priority.ALWAYS);
                HBox cardHeader = new HBox(8, indexBadge, cardSpacer, manualBadge, editedBadge);
                cardHeader.setAlignment(Pos.CENTER_LEFT);
                cardHeader.setOnMouseClicked(evt -> selectBubbleFromSidebar(currentBubble));

                // Fila con texto original a la izquierda y traduccion editable al lado
                HBox row = new HBox(8);

                // Bloque del texto original identificado por OCR
                VBox originalBox = new VBox(4);
                originalBox.getStyleClass().add("original-panel");
                originalBox.setMinWidth(108);
                originalBox.setPrefWidth(112);
                originalBox.setMaxWidth(112);
                originalBox.setOnMouseClicked(evt -> selectBubbleFromSidebar(currentBubble));
                Label originalTitle = new Label("ORIGINAL");
                originalTitle.getStyleClass().add("field-label");
                Label originalText = new Label(
                        bubble.getOriginalText() != null && !bubble.getOriginalText().isEmpty()
                                ? bubble.getOriginalText() : "-");
                originalText.setWrapText(true);
                originalText.getStyleClass().add("original-text");
                originalBox.getChildren().addAll(originalTitle, originalText);

                // Bloque de traduccion editable
                VBox translationBox = new VBox(4);
                translationBox.setMinWidth(0);
                HBox.setHgrow(translationBox, Priority.ALWAYS);
                Label translationTitle = new Label("TRANSLATION");
                translationTitle.getStyleClass().add("field-label");
                String initialText = bubble.getTranslatedText() != null ? bubble.getTranslatedText() : "";
                TextArea translationArea = new TextArea(initialText);
                translationArea.getStyleClass().add("translation-area");
                translationArea.setWrapText(true);
                translationArea.setPrefRowCount(3);
                translationArea.setMinHeight(68);
                translationArea.setPrefColumnCount(10);
                translationArea.setMaxWidth(Double.MAX_VALUE);
                // Texto confirmado al perder foco para registrar un unico comando reversible
                final String[] committedText = {initialText};
                final boolean[] committedEdited = {bubble.isEditedByUser()};
                translationArea.textProperty().addListener((obs, oldText, newText) -> {
                    if (rebuildingBubblePanel || currentPage() != page) {
                        return;
                    }
                    // Propagamos la edicion al modelo y al render de vista previa
                    currentBubble.setTranslatedText(newText);
                    currentBubble.setEditedByUser(true);
                    currentBubble.setState(BlockState.MANUAL_EDITED);
                    page.setState(PageState.EDITED);
                    page.getMetadata().setState(WorkflowStage.MANUAL_EDITED.name());
                    page.getMetadata().setTimestamp(System.currentTimeMillis());
                    editedBadge.setVisible(true);
                    editedBadge.setManaged(true);
                    markDirty();
                    schedulePreviewRefresh(page);
                    statusLabel.setText("Bubble updated.");
                });
                translationArea.focusedProperty().addListener((obs, was, now) -> {
                    if (!was || now || rebuildingBubblePanel || currentPage() != page) {
                        return;
                    }
                    String currentText = currentBubble.getTranslatedText() != null
                            ? currentBubble.getTranslatedText() : "";
                    if (!Objects.equals(committedText[0], currentText)) {
                        // El modelo ya tiene el texto; registramos el comando para undo/redo
                        CommandHistory history = historyFor(page);
                        history.execute(new EditTextCommand(currentBubble, committedText[0], currentText,
                                committedEdited[0], true), () -> {
                            // Accion vacia: el cambio ya fue aplicado al modelo durante la escritura
                        });
                        committedText[0] = currentText;
                        committedEdited[0] = true;
                        refreshIssues();
                        updateControls();
                    }
                });
                translationBox.getChildren().addAll(translationTitle, translationArea);

                row.getChildren().addAll(originalBox, translationBox);
                card.getChildren().addAll(cardHeader, row);
                bubbleList.getChildren().add(card);
            }
            if (shown == 0) {
                showBubblePlaceholder("No bubbles match filter",
                        "Change the filter to see all blocks on this page.");
            }
        } finally {
            // La reconstruccion termino: los listeners vuelven a estar activos
            rebuildingBubblePanel = false;
        }
    }

    /**
     * Selecciona un bloque desde el panel lateral y sincroniza el lienzo.
     * @param bubble bloque a seleccionar
     */
    private void selectBubbleFromSidebar(Bubble bubble) {
        if (bubble == null || bubble == selectedBubble) {
            return;
        }
        selectedBubble = bubble;
        loadProperties(bubble);
        if (translatedPane != null) {
            syncingSelection = true;
            try {
                translatedPane.selectBubble(bubble);
            } finally {
                syncingSelection = false;
            }
        }
        updateControls();
    }

    /**
     * Muestra un estado vacio centrado en el panel de globos.
     * @param title titulo del estado vacio
     * @param detail texto de ayuda bajo el titulo
     */
    private void showBubblePlaceholder(String title, String detail) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("empty-title");
        Label detailLabel = new Label(detail);
        detailLabel.getStyleClass().add("empty-text");
        detailLabel.setWrapText(true);
        detailLabel.setMaxWidth(260);
        VBox box = new VBox(6, titleLabel, detailLabel);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(30, 16, 16, 16));
        bubbleList.getChildren().add(box);
    }

    /**
     * Devuelve el glosario del proyecto activo o un mapa vacio.
     * @return glosario inmutable
     */
    private Map<String, String> currentGlossary() {
        if (currentProject == null) {
            return Collections.emptyMap();
        }
        return currentProject.getGlossary();
    }

    /**
     * Ejecuta el pipeline OCR -> inpainting -> traduccion sobre la pagina actual.
     * Si la pagina ya tiene contenido se reprocesa conservando ediciones manuales.
     * El trabajo pesado se ejecuta en segundo plano para que la interfaz nunca se congele.
     */
    private void handleProcessPage() {
        // Evitamos solapar dos operaciones largas
        if (busy) {
            return;
        }
        // Validamos que haya una pagina seleccionada
        if (currentPageIndex < 0 || currentPageIndex >= pages.size()) {
            statusLabel.setText("Open a page first.");
            return;
        }
        setManualSelectionEnabled(false);
        final Page page = pages.get(currentPageIndex);
        final int pageNumber = currentPageIndex + 1;
        final PageState previousState = page.getState();
        final String source = currentSourceCode();
        final String target = currentTargetCode();
        final Map<String, String> glossary = currentGlossary();
        final String context = contextField.getText();

        // Mostramos el progreso y bloqueamos acciones mientras se procesa
        setBusy(true, "Translating page " + pageNumber + "...");
        page.setState(PageState.PROCESSING);
        page.getMetadata().setState(WorkflowStage.TRANSLATION_PENDING.name());
        Task<ReprocessResult> task = new Task<>() {
            @Override
            protected ReprocessResult call() throws Exception {
                // OCR, inpainting y traduccion se ejecutan fuera del hilo de JavaFX
                return translationController.reprocessPageDetailed(page, source, target, glossary, context);
            }
        };
        task.setOnSucceeded(event -> {
            ReprocessResult result = task.getValue();
            Page processed = result.getPage();
            // Trasladamos los resultados a la pagina actual conservando su identidad
            page.setCleanedImage(processed.getCleanedImage());
            page.setBubbles(processed.getBubbles());
            page.setDocumentWithoutSync(processed.getDocument().copy());
            page.setState(result.getPreservedBlocks() > 0 ? PageState.EDITED : PageState.APPROVED);
            String note = page.getMetadata().getNote();
            if (!result.getConflicts().isEmpty()) {
                String extra = "Conflictos: " + String.join(" | ", result.getConflicts());
                page.getMetadata().setNote((note == null || note.isEmpty() ? "" : note + "; ") + extra);
            }
            // Un reproceso exitoso reinicia el historial de la pagina
            CommandHistory history = histories.get(page);
            if (history != null) {
                history.clear();
            }
            markDirty();
            // Restauramos los controles y refrescamos la vista en el hilo de UI
            setBusy(false, null);
            showCurrentPage();
            int bubbleCount = page.getBubbles().size();
            if (bubbleCount == 0) {
                statusLabel.setText("No dialogue was found on page " + pageNumber + ".");
            } else {
                statusLabel.setText("Page " + pageNumber + ": kept " + result.getPreservedBlocks()
                        + ", translated " + result.getNewlyTranslated()
                        + (result.getConflicts().isEmpty() ? "" : ", " + result.getConflicts().size()
                        + " conflict(s)") + ". " + bubbleCount + " bubble(s) ready to review.");
            }
            logger.info("Pagina {} reprocesada: {} conservados, {} traducidos, {} conflictos",
                    pageNumber, result.getPreservedBlocks(), result.getNewlyTranslated(),
                    result.getConflicts().size());
            saveProjectAsync(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al procesar la pagina {}: {}", pageNumber,
                    error == null ? "error desconocido" : error.getMessage(), error);
            page.setState(previousState);
            page.getMetadata().setState(WorkflowStage.ERROR.name());
            page.getMetadata().setNote(error == null ? "Error de traduccion"
                    : String.valueOf(error.getMessage()));
            page.getMetadata().setTimestamp(System.currentTimeMillis());
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("We couldn't translate this page. Check the selected service and try again.");
        });
        startDaemon(task, "translate-page");
    }

    /**
     * Procesa una pagina dentro de un lote conservando contenido manual si existe.
     * @param page pagina a procesar
     * @param source idioma origen
     * @param target idioma destino
     * @param glossary glosario del proyecto
     * @param context contexto opcional
     * @throws Exception si el OCR, inpainting o traduccion fallan
     */
    private void processPageForBulk(Page page, String source, String target,
                                    Map<String, String> glossary, String context) throws Exception {
        if (page.getBubbles().isEmpty() && page.getCleanedImage() == null) {
            Page processed = translationController.processImage(page.getOriginalImage(), source, target);
            page.setCleanedImage(processed.getCleanedImage());
            page.setBubbles(processed.getBubbles());
            page.setDocumentWithoutSync(processed.getDocument().copy());
            page.setState(PageState.APPROVED);
            page.getMetadata().setState(WorkflowStage.TRANSLATED.name());
        } else {
            ReprocessResult result = translationController.reprocessPageDetailed(
                    page, source, target, glossary, context);
            Page processed = result.getPage();
            page.setCleanedImage(processed.getCleanedImage());
            page.setBubbles(processed.getBubbles());
            page.setDocumentWithoutSync(processed.getDocument().copy());
            page.setState(result.getPreservedBlocks() > 0 ? PageState.EDITED : PageState.APPROVED);
        }
    }

    /**
     * Traduce secuencialmente todas las paginas pendientes del proyecto.
     * Las paginas ya traducidas o editadas se omiten para no retraducirlas.
     * Un fallo por pagina se registra y el lote continua; la cancelacion se atiende entre paginas.
     */
    private void handleTranslateAll() {
        // Validamos que no haya otra operacion activa y existan paginas
        if (busy) {
            return;
        }
        if (pages.isEmpty()) {
            statusLabel.setText("Open a page first.");
            return;
        }
        setManualSelectionEnabled(false);
        final String source = currentSourceCode();
        final String target = currentTargetCode();
        final Map<String, String> glossary = currentGlossary();
        final String context = contextField.getText();
        final List<Page> pending = new ArrayList<>();
        for (Page page : pages) {
            if (!isPageTranslated(page)) {
                pending.add(page);
            }
        }
        if (pending.isEmpty()) {
            statusLabel.setText("All pages are already translated.");
            return;
        }
        this.translateAllRunning = true;
        this.translateAllProcessed = 0;
        this.translateAllFailed = 0;
        this.translateAllTotal = pending.size();
        final CancellationToken token = new CancellationToken();
        this.bulkToken = token;
        setBusy(true, "Translating 0 of " + pending.size() + " page(s)...");
        UpdateCancelVisibility();

        Task<BulkProcessor.Result> task = new Task<>() {
            @Override
            protected BulkProcessor.Result call() {
                BulkProcessor.Listener listener = new BulkProcessor.Listener() {
                    @Override
                    public void onPageStarted(Page page, int position, int total) {
                        Platform.runLater(() -> {
                            if (!translateAllRunning) {
                                return;
                            }
                            statusLabel.setText("Translating page " + (page.getIndex() + 1) + " ("
                                    + (position + 1) + " of " + total + ")...");
                        });
                    }

                    @Override
                    public void onPageFinished(Page page, int position, int total, Exception error) {
                        Platform.runLater(() -> {
                            if (translateAllRunning) {
                                translateAllProcessed++;
                                if (error != null) {
                                    translateAllFailed++;
                                }
                            }
                            if (error == null) {
                                CommandHistory history = histories.get(page);
                                if (history != null) {
                                    history.clear();
                                }
                                statusLabel.setText("Translated page " + (page.getIndex() + 1)
                                        + " (" + (position + 1) + " of " + total + ").");
                            } else {
                                page.setState(PageState.PENDING);
                                page.getMetadata().setState(WorkflowStage.ERROR.name());
                                page.getMetadata().setNote(error.getMessage());
                                statusLabel.setText("Page " + (page.getIndex() + 1)
                                        + " failed; continuing with the next page.");
                            }
                            markDirty();
                            if (page == currentPage()) {
                                showCurrentPage();
                            }
                        });
                    }
                };
                return BulkProcessor.process(pending, page -> processPageForBulk(page, source, target,
                        glossary, context), token, listener);
            }
        };
        task.setOnSucceeded(event -> {
            BulkProcessor.Result result = task.getValue();
            this.translateAllRunning = false;
            this.bulkToken = null;
            UpdateCancelVisibility();
            int succeeded = result.getSucceeded().size();
            int failed = result.getErrors().size();
            for (Page page : pending) {
                if (result.getErrors().containsKey(page.getIndex())) {
                    page.setState(PageState.PENDING);
                }
            }
            setBusy(false, null);
            showCurrentPage();
            if (result.isCancelled()) {
                statusLabel.setText("Translation cancelled: " + succeeded + " page(s) completed"
                        + (failed > 0 ? ", " + failed + " failed" : "") + ".");
            } else if (failed > 0) {
                statusLabel.setText("Translated " + succeeded + " page(s); " + failed
                        + " failed. Check the marked pages and try again.");
            } else {
                statusLabel.setText("Translated " + succeeded + " page(s). Showing page "
                        + (currentPageIndex + 1) + " of " + pages.size() + ".");
            }
            if (succeeded > 0 || failed > 0) {
                markDirty();
                saveProjectAsync(false);
            }
            logger.info("Traduccion en lote terminada: {} exitosas, {} fallidas, cancelada={}",
                    succeeded, failed, result.isCancelled());
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error inesperado en la traduccion en lote: {}",
                    error == null ? "error desconocido" : error.getMessage(), error);
            this.translateAllRunning = false;
            this.bulkToken = null;
            UpdateCancelVisibility();
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("Translation stopped unexpectedly. Check the selected service and try again.");
        });
        startDaemon(task, "translate-all");
    }

    /**
     * Ajusta la visibilidad del boton Cancelar segun el lote activo.
     */
    private void UpdateCancelVisibility() {
        boolean show = translateAllRunning && !busy ? false : translateAllRunning;
        cancelButton.setVisible(show);
        cancelButton.setManaged(show);
        cancelButton.setDisable(!translateAllRunning || bulkToken == null || bulkToken.isCancelled());
    }

    /**
     * Cancela el lote de traduccion activo de forma cooperativa.
     */
    private void cancelBulkTranslation() {
        if (bulkToken != null) {
            bulkToken.cancel();
            cancelButton.setDisable(true);
            statusLabel.setText("Cancelling after the current page finishes...");
        }
    }

    /**
     * Indica si una pagina ya fue traducida o editada y no debe reprocesarse.
     * @param page pagina a comprobar
     * @return true si ya tiene traduccion o edicion manual
     */
    private static boolean isPageTranslated(Page page) {
        // Las paginas APPROVED o EDITED se consideran terminadas
        if (page == null) {
            return true;
        }
        return page.getState() == PageState.APPROVED || page.getState() == PageState.EDITED;
    }

    /**
     * Cuenta cuantas paginas del proyecto tienen traduccion o edicion.
     * @return numero de paginas traducidas
     */
    private int countTranslatedPages() {
        // Se usa para mostrar el progreso al reanudar un proyecto
        int count = 0;
        for (Page page : pages) {
            if (isPageTranslated(page)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Activa o desactiva la seleccion manual de una zona sobre la pagina original.
     * @param enabled true para permitir arrastrar una seleccion
     */
    private void setManualSelectionEnabled(boolean enabled) {
        // Guardamos el estado del modo y actualizamos el boton y la vista original
        this.manualSelectionMode = enabled;
        this.manualButton.setText(enabled ? "Cancel Selection" : "Select Missed Text");
        if (this.originalPane != null) {
            this.originalPane.setSelectionEnabled(enabled && !this.busy);
        }
        if (enabled) {
            statusLabel.setText("Drag over missed text or a bubble on the original page. "
                    + "Existing translated bubbles will not be changed.");
        } else if (!busy) {
            statusLabel.setText("Selection mode off.");
        }
    }

    /**
     * Procesa una region seleccionada manualmente como globo nuevo sin retocar los existentes.
     * @param x coordenada X en pixeles de la imagen original
     * @param y coordenada Y en pixeles de la imagen original
     * @param width ancho de la seleccion
     * @param height alto de la seleccion
     */
    private void handleManualRegion(int x, int y, int width, int height) {
        // Ignoramos selecciones mientras hay otra operacion en curso
        if (busy) {
            return;
        }
        final Page page = currentPage();
        if (page == null) {
            statusLabel.setText("Open a page first.");
            return;
        }
        // Salimos del modo seleccion para mostrar el progreso
        setManualSelectionEnabled(false);
        final String source = currentSourceCode();
        final String target = currentTargetCode();
        final PageState previousState = page.getState();
        setBusy(true, "Processing selected area...");
        Task<Page> task = new Task<>() {
            @Override
            protected Page call() throws Exception {
                // Solo se ejecutan OCR, inpainting y traduccion sobre la region nueva
                return translationController.processManualRegion(page, x, y, width, height, source, target);
            }
        };
        task.setOnSucceeded(event -> {
            Page result = task.getValue();
            // Conservamos los globos, capas y mascaras existentes y actualizamos la pagina
            page.setCleanedImage(result.getCleanedImage());
            page.setBubbles(result.getBubbles());
            page.setDocumentWithoutSync(result.getDocument().copy());
            page.setState(PageState.EDITED);
            CommandHistory history = histories.get(page);
            if (history != null) {
                history.clear();
            }
            markDirty();
            setBusy(false, null);
            showCurrentPage();
            // Seleccionamos el ultimo globo manual anadido para editarlo directamente
            Bubble lastManual = null;
            for (Bubble bubble : page.getBubbles()) {
                if (bubble != null && bubble.isManual()) {
                    lastManual = bubble;
                }
            }
            if (lastManual != null) {
                selectBubbleFromSidebar(lastManual);
            }
            int count = page.getBubbles().size();
            statusLabel.setText("Manual bubble added (" + count + " total on this page). "
                    + "Existing translations were kept.");
            logger.info("Globo manual agregado en la pagina {} ({} globos en total)",
                    currentPageIndex + 1, count);
            saveProjectAsync(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al procesar la seleccion manual: {}",
                    error == null ? "error desconocido" : error.getMessage(), error);
            page.setState(previousState);
            if (error != null) {
                page.getMetadata().setState(WorkflowStage.ERROR.name());
                page.getMetadata().setNote(String.valueOf(error.getMessage()));
            }
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("We couldn't process that area. Try a larger selection around the text "
                    + "or check the selected service.");
        });
        startDaemon(task, "manual-region");
    }

    /**
     * Crea un bloque de texto manual al arrastrar con la herramienta Add Text.
     * @param page pagina activa
     * @param x x en pixeles de imagen
     * @param y y en pixeles de imagen
     * @param width ancho en pixeles
     * @param height alto en pixeles
     */
    private void handleCreateTextBlock(Page page, int x, int y, int width, int height) {
        if (busy || page == null) {
            return;
        }
        int imageW = page.getOriginalImage() != null ? page.getOriginalImage().getWidth() : width;
        int imageH = page.getOriginalImage() != null ? page.getOriginalImage().getHeight() : height;
        int w = Math.max(16, Math.min(width, imageW));
        int h = Math.max(16, Math.min(height, imageH));
        int bx = Math.max(0, Math.min(x, Math.max(0, imageW - w)));
        int by = Math.max(0, Math.min(y, Math.max(0, imageH - h)));
        Bubble bubble = new Bubble();
        bubble.setId("manual-" + UUID.randomUUID());
        bubble.setX(bx);
        bubble.setY(by);
        bubble.setWidth(w);
        bubble.setHeight(h);
        bubble.setOriginalText("");
        bubble.setTranslatedText("");
        bubble.setManual(true);
        bubble.setEditedByUser(true);
        bubble.setState(BlockState.MANUAL_EDITED);
        bubble.setStyle(new TextStyle());
        bubble.setVisible(true);
        executeCommand(page, new AddTextBlockCommand(page, bubble));
        markPageEdited(page, bubble);
        // Volvemos a Select para poder mover/redimensionar el bloque recien creado
        if (toolCombo != null) {
            toolCombo.setValue("Select");
        }
        selectedBubble = bubble;
        loadProperties(bubble);
        rebuildBubblePanel(page);
        if (translatedPane != null) {
            translatedPane.updateBubbles(page.getBubbles());
            syncingSelection = true;
            try {
                translatedPane.selectBubble(bubble);
            } finally {
                syncingSelection = false;
            }
        }
        statusLabel.setText("Text block created. Double-click it to type the translation.");
    }

    /**
     * Crea un bloque de texto en el centro de la pagina desde el boton del panel.
     */
    private void handleCreateDefaultBlock() {
        Page page = currentPage();
        if (page == null || busy) {
            return;
        }
        int imageW = page.getOriginalImage() != null ? page.getOriginalImage().getWidth() : 600;
        int imageH = page.getOriginalImage() != null ? page.getOriginalImage().getHeight() : 800;
        int w = Math.min(220, Math.max(40, imageW / 3));
        int h = Math.min(110, Math.max(40, imageH / 6));
        handleCreateTextBlock(page, (imageW - w) / 2, (imageH - h) / 2, w, h);
    }

    /**
     * Duplica el bloque seleccionado con un ID nuevo y un pequeno desplazamiento.
     */
    private void handleDuplicateSelected() {
        Page page = currentPage();
        Bubble source = selectedBubble;
        if (busy || page == null || source == null) {
            return;
        }
        int imageW = page.getOriginalImage() != null ? page.getOriginalImage().getWidth() : source.getX() + source.getWidth();
        int imageH = page.getOriginalImage() != null ? page.getOriginalImage().getHeight() : source.getY() + source.getHeight();
        Bubble copy = source.copy();
        copy.setId("copy-" + UUID.randomUUID());
        copy.setX(Math.max(0, Math.min(Math.max(0, imageW - source.getWidth()), source.getX() + 16)));
        copy.setY(Math.max(0, Math.min(Math.max(0, imageH - source.getHeight()), source.getY() + 16)));
        copy.setManual(true);
        copy.setEditedByUser(true);
        copy.setState(BlockState.MANUAL_EDITED);
        copy.setVisible(true);
        executeCommand(page, new AddTextBlockCommand(page, copy));
        markPageEdited(page, copy);
        selectedBubble = copy;
        loadProperties(copy);
        rebuildBubblePanel(page);
        if (translatedPane != null) {
            translatedPane.updateBubbles(page.getBubbles());
            syncingSelection = true;
            try {
                translatedPane.selectBubble(copy);
            } finally {
                syncingSelection = false;
            }
        }
        statusLabel.setText("Block duplicated.");
    }

    /**
     * Elimina el bloque seleccionado mediante comando reversible.
     */
    private void handleDeleteSelected() {
        Page page = currentPage();
        Bubble target = selectedBubble;
        if (busy || page == null || target == null) {
            return;
        }
        executeCommand(page, new DeleteTextBlockCommand(page, target));
        selectedBubble = null;
        loadProperties(null);
        markPageEdited(page, null);
        rebuildBubblePanel(page);
        if (translatedPane != null) {
            translatedPane.updateBubbles(page.getBubbles());
        }
        statusLabel.setText("Block deleted. Use Undo to restore it.");
    }

    /**
     * Retraduce solo el bloque seleccionado conservando el texto anterior si falla.
     */
    private void handleRetranslateSelected() {
        Page page = currentPage();
        Bubble target = selectedBubble;
        if (busy || page == null || target == null) {
            return;
        }
        final String source = currentSourceCode();
        final String targetLang = currentTargetCode();
        final Map<String, String> glossary = currentGlossary();
        final String context = contextField.getText();
        final String oldText = target.getTranslatedText();
        final boolean oldEdited = target.isEditedByUser();
        final Bubble workingCopy = target.copy();
        setBusy(true, "Retranslating block...");
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return translationController.translateBlock(workingCopy, source, targetLang, glossary, context);
            }
        };
        task.setOnSucceeded(event -> {
            String translated = task.getValue();
            if (!Objects.equals(oldText, translated)) {
                // El cambio ya se calculo sobre una copia; se aplica en UI mediante comando
                executeCommand(page, new EditTextCommand(target, oldText, translated, oldEdited, true));
                target.setState(BlockState.TRANSLATED);
                markPageEdited(page, target);
            }
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("Block retranslated.");
            logger.info("Bloque {} retraducido en la pagina {}", target.getId(), currentPageIndex + 1);
            saveProjectAsync(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al retraducir el bloque {}: {}", target.getId(),
                    error == null ? "error desconocido" : error.getMessage(), error);
            setBusy(false, null);
            statusLabel.setText("We couldn't retranslate this block. The previous translation was kept.");
        });
        startDaemon(task, "retranslate-block");
    }

    /**
     * Procesa un trazo de mascara de limpieza (pincel o borrador) y regenera la limpieza.
     * @param page pagina activa
     * @param points puntos del trazo en pixeles de imagen
     * @param radius radio del pincel en pixeles
     * @param erase true si es borrador
     */
    private void handleMaskStroke(Page page, List<double[]> points, double radius, boolean erase) {
        if (busy || page == null || points == null || points.isEmpty()) {
            return;
        }
        List<double[]> polygon = new ArrayList<>();
        for (double[] p : points) {
            if (p != null && p.length >= 2) {
                polygon.add(new double[]{p[0], p[1]});
            }
        }
        if (polygon.isEmpty()) {
            return;
        }
        // Un punto unico se representa con un segmento minimo para dibujar un punto redondo
        if (polygon.size() == 1) {
            double[] p = polygon.get(0);
            polygon.add(new double[]{p[0] + 0.1, p[1]});
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] p : polygon) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        double pad = Math.max(1.0, radius);
        com.mangatl.models.Region region = new com.mangatl.models.Region();
        region.setId("region-" + UUID.randomUUID());
        region.setX(Math.max(0, minX - pad));
        region.setY(Math.max(0, minY - pad));
        region.setWidth(Math.max(1, maxX - minX + pad * 2));
        region.setHeight(Math.max(1, maxY - minY + pad * 2));
        region.setPolygon(polygon);
        CleaningMask mask = new CleaningMask("mask-" + UUID.randomUUID(), region, "manual");
        mask.setType(erase ? "erase" : "brush");
        mask.setState("PENDING");
        mask.putParameter("radius", String.valueOf(Math.max(1.0, radius)));
        if (erase) {
            mask.putParameter("erase", "true");
        }
        executeCommand(page, new ModifyCleaningMaskCommand(page.getDocument(), null, mask));
        markPageEdited(page, null);
        applyCleaningAsync(page, erase
                ? "Eraser mask applied and cleaning regenerated."
                : "Brush mask applied and cleaning regenerated.");
    }

    /**
     * Regenera la limpieza de forma no destructiva en segundo plano.
     * Si falla se conserva la limpieza anterior.
     * @param page pagina a limpiar
     * @param successMessage mensaje de exito
     */
    private void applyCleaningAsync(Page page, String successMessage) {
        if (busy || page == null) {
            return;
        }
        setBusy(true, "Regenerating cleaning from original...");
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                translationController.applyManualCleaning(page);
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            setBusy(false, null);
            markDirty();
            refreshIssues();
            showCurrentPage();
            statusLabel.setText(successMessage);
            saveProjectAsync(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al regenerar la limpieza: {}",
                    error == null ? "error desconocido" : error.getMessage(), error);
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("We couldn't regenerate the cleaning. The previous cleaned image was kept.");
        });
        startDaemon(task, "apply-cleaning");
    }

    /**
     * Restaura la vista original sin borrar las mascaras guardadas.
     */
    private void handleRestoreOriginal() {
        Page page = currentPage();
        if (busy || page == null) {
            return;
        }
        translationController.restoreOriginal(page);
        page.setState(PageState.EDITED);
        page.getMetadata().setState(WorkflowStage.CLEANING_PENDING.name());
        markDirty();
        showCurrentPage();
        statusLabel.setText("Original view restored. Masks are kept; use Apply Cleaning to rebuild.");
        scheduleAutoSave();
    }

    /**
     * Alterna la vista previa entre la pagina original y el resultado final.
     */
    private void toggleBeforeAfter() {
        Page page = currentPage();
        if (busy || page == null) {
            return;
        }
        this.showOriginalBefore = !this.showOriginalBefore;
        beforeAfterButton.setText(this.showOriginalBefore ? "Show Result" : "Before / After");
        refreshRenderedPreview(page);
        statusLabel.setText(this.showOriginalBefore
                ? "Showing original page (before)." : "Showing final result (after).");
    }

    /**
     * Marca la pagina actual como aprobada en el flujo de trabajo.
     */
    private void handleApprovePage() {
        Page page = currentPage();
        if (busy || page == null) {
            return;
        }
        page.setState(PageState.APPROVED);
        page.getMetadata().setState(WorkflowStage.APPROVED.name());
        page.getMetadata().setTimestamp(System.currentTimeMillis());
        page.getMetadata().setNote("Pagina aprobada");
        markDirty();
        refreshIssues();
        statusLabel.setText("Page " + (currentPageIndex + 1) + " approved.");
        scheduleAutoSave();
    }

    /**
     * Actualiza la lista global de incidencias (sin traduccion, desbordes y errores).
     */
    private void refreshIssues() {
        issues.clear();
        for (Page page : pages) {
            if (page == null) {
                continue;
            }
            issues.addAll(IssueDetector.detect(page));
            String state = page.getMetadata().getState();
            if (state != null && WorkflowStage.ERROR.name().equalsIgnoreCase(state.trim())) {
                String note = page.getMetadata().getNote();
                issues.add(new PageIssue(page.getIndex(), null, PageIssue.Type.PROCESSING_ERROR,
                        note == null || note.trim().isEmpty() ? "Processing error" : note));
            }
        }
        if (issues.isEmpty()) {
            issueCursor = -1;
        } else if (issueCursor >= issues.size()) {
            issueCursor = 0;
        }
        if (issueLabel != null) {
            issueLabel.setText(issues.isEmpty() ? "No issues" : issues.size() + " issue(s)");
        }
        if (issuesButton != null) {
            issuesButton.setDisable(busy || issues.isEmpty() || pages.isEmpty());
        }
    }

    /**
     * Navega a la siguiente incidencia global seleccionando su pagina y bloque.
     */
    private void navigateNextIssue() {
        if (busy) {
            return;
        }
        if (issues.isEmpty()) {
            statusLabel.setText("No issues found.");
            return;
        }
        if (issueCursor < issues.size() - 1) {
            issueCursor++;
        } else {
            issueCursor = 0;
        }
        PageIssue issue = issues.get(issueCursor);
        int pageIndex = issue.getPageIndex();
        if (pageIndex >= 0 && pageIndex < pages.size() && pageIndex != currentPageIndex) {
            currentPageIndex = pageIndex;
            syncProjectPageIndex();
            showCurrentPage();
        }
        Page page = currentPage();
        Bubble target = null;
        if (page != null && issue.getBlockId() != null) {
            for (Bubble bubble : page.getBubbles()) {
                if (bubble != null && issue.getBlockId().equals(bubble.getId())) {
                    target = bubble;
                    break;
                }
            }
        }
        if (target != null) {
            selectBubbleFromSidebar(target);
        }
        statusLabel.setText("Issue " + (issueCursor + 1) + " of " + issues.size() + ": " + issue);
    }

    /**
     * Abre el editor de glosario del proyecto (lineas "original = traduccion").
     */
    private void editGlossary() {
        if (currentProject == null) {
            statusLabel.setText("Open a project to edit its glossary.");
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Project glossary");
        dialog.setHeaderText("One entry per line in the form: original = translation");
        TextArea area = new TextArea();
        area.setPrefRowCount(12);
        area.setPrefColumnCount(36);
        StringBuilder initial = new StringBuilder();
        for (Map.Entry<String, String> entry : currentProject.getGlossary().entrySet()) {
            if (initial.length() > 0) {
                initial.append('\n');
            }
            initial.append(entry.getKey()).append(" = ").append(entry.getValue());
        }
        area.setText(initial.toString());
        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(new VBox(8, new Label("Glossary entries:"), area));
        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && saveType.equals(result.get())) {
            Map<String, String> parsed = new LinkedHashMap<>();
            int ignored = 0;
            for (String rawLine : area.getText().split("\\r?\\n")) {
                String line = rawLine == null ? "" : rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int sep = line.indexOf('=');
                if (sep <= 0) {
                    ignored++;
                    continue;
                }
                String key = line.substring(0, sep).trim();
                String value = line.substring(sep + 1).trim();
                if (key.isEmpty()) {
                    ignored++;
                    continue;
                }
                parsed.put(key, value);
            }
            currentProject.setGlossary(parsed);
            markDirty();
            statusLabel.setText("Glossary saved with " + parsed.size() + " entr"
                    + (parsed.size() == 1 ? "y" : "ies")
                    + (ignored > 0 ? " (" + ignored + " invalid line(s) ignored)" : "") + ".");
            scheduleAutoSave();
        }
    }

    /**
     * Deshace el ultimo comando de la pagina actual.
     */
    private void undoCurrent() {
        if (busy) {
            return;
        }
        Page page = currentPage();
        if (page == null) {
            return;
        }
        CommandHistory history = histories.get(page);
        if (history == null || !history.canUndo()) {
            statusLabel.setText("Nothing to undo on this page.");
            return;
        }
        String description = history.peekUndoDescription();
        history.undo();
        afterHistoryChange(page, description, "Undid change.");
    }

    /**
     * Rehace el ultimo comando deshecho de la pagina actual.
     */
    private void redoCurrent() {
        if (busy) {
            return;
        }
        Page page = currentPage();
        if (page == null) {
            return;
        }
        CommandHistory history = histories.get(page);
        if (history == null || !history.canRedo()) {
            statusLabel.setText("Nothing to redo on this page.");
            return;
        }
        String description = history.peekRedoDescription();
        history.redo();
        afterHistoryChange(page, description, "Redid change.");
    }

    /**
     * Refresca la interfaz tras undo/redo y regenera limpieza si cambio una mascara.
     * @param page pagina afectada
     * @param description descripcion del comando aplicado
     * @param verb mensaje base
     */
    private void afterHistoryChange(Page page, String description, String verb) {
        markDirty();
        refreshIssues();
        if ("Modify cleaning mask".equals(description)) {
            applyCleaningAsync(page, verb + " Cleaning regenerated.");
        } else {
            showCurrentPage();
            statusLabel.setText(verb);
        }
        scheduleAutoSave();
    }

    /**
     * Exporta las paginas (con la version limpia si existe) al formato elegido.
     */
    private void handleExport() {
        // Validamos que haya paginas cargadas
        if (pages.isEmpty()) {
            statusLabel.setText("Open a page first.");
            return;
        }
        // Proponemos un nombre de archivo basado en el original y el idioma destino
        String originalName = selectedFile != null ? selectedFile.getName() : "translated";
        if ((originalName == null || originalName.trim().isEmpty()) && currentProject != null) {
            originalName = currentProject.getSourceFileName();
        }
        if (originalName == null || originalName.trim().isEmpty()) {
            originalName = "translated.cbz";
        }
        String base = originalName;
        String ext = selectedFile != null ? FormatHandlerFactory.extensionOf(selectedFile) : "";
        int dot = originalName.lastIndexOf('.');
        if (dot > 0) {
            base = originalName.substring(0, dot);
        }
        if (ext == null || ext.isEmpty()) {
            ext = "cbz";
        }
        String targetSuffix = currentTargetCode();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export translated manga");
        chooser.setInitialFileName(base + "_" + targetSuffix + "." + ext);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(ext.toUpperCase() + " file", "*." + ext));
        File outputFile = chooser.showSaveDialog(this.getScene() != null ? this.getScene().getWindow() : null);
        if (outputFile == null) {
            return;
        }
        // Copiamos la lista y creamos instantaneas estables para el hilo de fondo
        final List<Page> snapshots = new ArrayList<>();
        for (Page page : pages) {
            if (page != null) {
                snapshots.add(snapshotForRender(page));
            }
        }
        setBusy(true, "Preparing export...");
        Task<Integer> task = new Task<>() {
            @Override
            protected Integer call() throws Exception {
                // Renderizamos cada pagina con el renderer unificado a resolucion original
                List<BufferedImage> outputPages = new ArrayList<>();
                for (Page page : snapshots) {
                    outputPages.add(PageRenderer.renderPage(page));
                }
                // Exportamos usando el handler del formato de salida
                exportService.export(outputPages, outputFile);
                return outputPages.size();
            }
        };
        task.setOnSucceeded(event -> {
            setBusy(false, null);
            statusLabel.setText("Exported " + task.getValue() + " page(s) to " + outputFile.getName());
            logger.info("Exportacion completada: {}", outputFile.getAbsolutePath());
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al exportar a {}: {}", outputFile.getName(),
                    error == null ? "error desconocido" : error.getMessage(), error);
            setBusy(false, null);
            statusLabel.setText("We couldn't export this file. Try another name or location.");
        });
        startDaemon(task, "export-pages");
    }

    /**
     * Vuelve al panel principal guardando antes el proyecto si tiene cambios.
     */
    private void handleBack() {
        // No abandonamos el editor mientras una operacion larga sigue en curso
        if (busy) {
            statusLabel.setText("Wait for the current operation to finish before leaving the editor.");
            return;
        }
        if (currentProject != null && dirty) {
            // El guardado usa una copia, asi puede terminar aunque cambie la pantalla
            saveProjectAsync(false);
        }
        this.screenController.showMainScreen();
    }

    /**
     * Actualiza los idiomas del proyecto activo y programa autoguardado.
     */
    private void onLanguageChanged() {
        // Los combos pueden cambiar durante la carga de un proyecto sin que sea edicion
        if (currentProject == null) {
            return;
        }
        String source = currentSourceCode();
        String target = currentTargetCode();
        if (!source.equals(currentProject.getSourceLanguage())
                || !target.equals(currentProject.getTargetLanguage())) {
            currentProject.setSourceLanguage(source);
            currentProject.setTargetLanguage(target);
            markDirty();
            scheduleAutoSave();
        }
    }

    /**
     * Traduce la seleccion de herramienta a EditorTool y la aplica al lienzo.
     */
    private void onToolChanged() {
        String value = toolCombo.getValue();
        EditorTool parsed = EditorTool.SELECT;
        if ("Add Text".equals(value)) {
            parsed = EditorTool.TEXT;
        } else if ("Region".equals(value)) {
            parsed = EditorTool.REGION;
        } else if ("Mask Brush".equals(value)) {
            parsed = EditorTool.MASK_BRUSH;
        } else if ("Mask Eraser".equals(value)) {
            parsed = EditorTool.MASK_ERASER;
        } else if ("Pan".equals(value)) {
            parsed = EditorTool.PAN;
        }
        this.currentTool = parsed;
        if (translatedPane != null) {
            translatedPane.setEditorTool(parsed);
        }
        if (!busy && currentPage() != null) {
            switch (parsed) {
                case TEXT:
                    statusLabel.setText("Add Text: drag a box on the translated page to create a block.");
                    break;
                case REGION:
                    statusLabel.setText("Region: drag over missed text to process it as a manual block.");
                    break;
                case MASK_BRUSH:
                    statusLabel.setText("Mask Brush: paint over text to clean on the original image.");
                    break;
                case MASK_ERASER:
                    statusLabel.setText("Mask Eraser: restore original pixels inside the cleaning mask.");
                    break;
                case PAN:
                    statusLabel.setText("Pan: drag to move the view. Ctrl+wheel zooms.");
                    break;
                default:
                    statusLabel.setText("Select: click a block, drag to move, drag corners to resize.");
                    break;
            }
        }
    }

    /**
     * Marca el proyecto activo como modificado y programa su autoguardado.
     */
    private void markDirty() {
        this.dirty = true;
        scheduleAutoSave();
    }

    /**
     * Programa un autoguardado diferido para agrupar ediciones rapidas.
     */
    private void scheduleAutoSave() {
        if (currentProject == null) {
            return;
        }
        this.autoSaveDebounce.playFromStart();
    }

    /**
     * Sincroniza la pagina actual en el modelo del proyecto antes de guardar.
     */
    private void syncProjectPageIndex() {
        if (currentProject != null) {
            currentProject.setCurrentPageIndex(Math.max(0, currentPageIndex));
        }
    }

    /**
     * Guarda el proyecto activo en segundo plano usando una instantanea segura.
     * @param userInitiated true si el usuario pulso el boton Save para mostrar mensajes
     */
    private void saveProjectAsync(boolean userInitiated) {
        if (currentProject == null) {
            if (userInitiated) {
                statusLabel.setText("Open a file to create a project first.");
            }
            return;
        }
        if (busy) {
            if (userInitiated) {
                statusLabel.setText("Wait for the current operation to finish before saving.");
            }
            return;
        }
        if (saveInProgress) {
            // Encadenamos otro guardado para no perder los ultimos cambios
            saveQueued = true;
            return;
        }
        syncProjectPageIndex();
        currentProject.setSourceLanguage(currentSourceCode());
        currentProject.setTargetLanguage(currentTargetCode());
        final Project snapshot = ProjectStore.snapshot(currentProject);
        dirty = false;
        saveInProgress = true;
        if (userInitiated) {
            statusLabel.setText("Saving project...");
        }
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                projectStore.save(snapshot);
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            saveInProgress = false;
            if (userInitiated) {
                statusLabel.setText("Project saved.");
            }
            if (saveQueued) {
                saveQueued = false;
                saveProjectAsync(false);
            }
        });
        task.setOnFailed(event -> {
            saveInProgress = false;
            dirty = true;
            Throwable error = task.getException();
            logger.error("Error al guardar el proyecto: {}",
                    error == null ? "error desconocido" : error.getMessage(), error);
            if (userInitiated) {
                statusLabel.setText("We couldn't save the project. Check that the projects folder is writable.");
            }
        });
        startDaemon(task, "save-project");
    }

    /**
     * Obtiene el codigo de idioma origen seleccionado en la barra superior.
     * @return "ko" o "ja"
     */
    private String currentSourceCode() {
        return "Korean".equals(sourceCombo.getValue()) ? "ko" : "ja";
    }

    /**
     * Obtiene el codigo de idioma destino seleccionado en la barra superior.
     * @return "en" o "es"
     */
    private String currentTargetCode() {
        return "English".equals(targetCombo.getValue()) ? "en" : "es";
    }

    /**
     * Habilita o deshabilita controles segun el estado de la sesion de edicion.
     */
    private void updateControls() {
        // Indica si hay paginas cargadas
        boolean hasPages = !pages.isEmpty();
        // Durante una operacion larga no se permite iniciar otra ni cambiar de pagina
        boolean canInteract = hasPages && !busy;
        // Habilitamos navegacion y acciones solo cuando corresponde
        prevButton.setDisable(!canInteract || currentPageIndex <= 0);
        nextButton.setDisable(!canInteract || currentPageIndex >= pages.size() - 1);
        loadButton.setDisable(busy);
        saveButton.setDisable(busy || currentProject == null);
        processButton.setDisable(!canInteract);
        translateAllButton.setDisable(!canInteract);
        manualButton.setDisable(!canInteract);
        exportButton.setDisable(!canInteract);
        sourceCombo.setDisable(busy);
        targetCombo.setDisable(busy);
        if (toolCombo != null) {
            toolCombo.setDisable(!canInteract);
        }
        if (filterCombo != null) {
            filterCombo.setDisable(!canInteract);
        }
        Page page = currentPage();
        CommandHistory history = page != null ? histories.get(page) : null;
        if (undoButton != null) {
            undoButton.setDisable(!canInteract || history == null || !history.canUndo());
        }
        if (redoButton != null) {
            redoButton.setDisable(!canInteract || history == null || !history.canRedo());
        }
        if (applyCleaningButton != null) {
            applyCleaningButton.setDisable(!canInteract);
        }
        if (restoreOriginalButton != null) {
            restoreOriginalButton.setDisable(!canInteract);
        }
        if (beforeAfterButton != null) {
            beforeAfterButton.setDisable(!canInteract);
        }
        if (approveButton != null) {
            approveButton.setDisable(!canInteract);
        }
        if (glossaryButton != null) {
            glossaryButton.setDisable(busy || currentProject == null);
        }
        if (issuesButton != null) {
            issuesButton.setDisable(!canInteract || issues.isEmpty());
        }
        if (contextField != null) {
            contextField.setDisable(!canInteract);
        }
        if (cancelButton != null) {
            boolean show = translateAllRunning;
            cancelButton.setVisible(show);
            cancelButton.setManaged(show);
            cancelButton.setDisable(!translateAllRunning || bulkToken == null || bulkToken.isCancelled());
        }
        // Casillas de capas y panel de propiedades
        boolean propsDisabled = !canInteract || selectedBubble == null;
        if (cleaningLayerCheck != null) {
            cleaningLayerCheck.setDisable(!canInteract);
            textLayerCheck.setDisable(!canInteract);
            manualLayerCheck.setDisable(!canInteract);
        }
        if (fontFamilyCombo != null) {
            fontFamilyCombo.setDisable(propsDisabled);
            fontSizeSpinner.setDisable(propsDisabled);
            colorField.setDisable(propsDisabled);
            boldCheck.setDisable(propsDisabled);
            italicCheck.setDisable(propsDisabled);
            alignCombo.setDisable(propsDisabled);
            lineSpacingSpinner.setDisable(propsDisabled);
            rotationSpinner.setDisable(propsDisabled);
            autoFitButton.setDisable(propsDisabled);
            duplicateButton.setDisable(propsDisabled);
            deleteBlockButton.setDisable(propsDisabled);
            retranslateButton.setDisable(propsDisabled);
            createBlockButton.setDisable(!canInteract);
        }
        // La seleccion manual solo esta activa cuando hay pagina y no hay trabajo en curso
        if (originalPane != null) {
            originalPane.setSelectionEnabled(manualSelectionMode && canInteract);
        }
        // Actualizamos el indicador de pagina
        if (hasPages) {
            pageLabel.setText((currentPageIndex + 1) + " / " + pages.size());
        } else {
            pageLabel.setText("- / -");
        }
    }

    /**
     * Activa o desactiva el estado de trabajo en segundo plano.
     * @param busy true mientras se ejecuta una operacion larga
     * @param message mensaje visible (null para conservar el actual)
     */
    private void setBusy(boolean busy, String message) {
        this.busy = busy;
        this.busyIndicator.setVisible(busy);
        this.busyIndicator.setManaged(busy);
        if (message != null) {
            this.statusLabel.setText(message);
        }
        updateControls();
    }

    /**
     * Ejecuta una tarea JavaFX en un hilo daemon para no bloquear la interfaz.
     * @param task tarea a ejecutar
     * @param name nombre del hilo
     */
    private void startDaemon(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }
}
