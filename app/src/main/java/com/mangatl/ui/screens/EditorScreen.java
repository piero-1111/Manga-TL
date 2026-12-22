package com.mangatl.ui.screens;

import com.mangatl.config.AppConfig;
import com.mangatl.controllers.ScreenController;
import com.mangatl.controllers.TranslationController;
import com.mangatl.models.Bubble;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.models.Project;
import com.mangatl.services.ExportService;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.FormatHandlerFactory;
import com.mangatl.services.ProjectStore;
import com.mangatl.ui.components.BubbleRenderer;
import com.mangatl.ui.components.ImageEditorPane;
import com.mangatl.ui.components.ImageUtils;
import javafx.animation.PauseTransition;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * EditorScreen es la pantalla principal de edicion donde el usuario carga un
 * archivo (imagen, PDF o CBZ), ejecuta el pipeline OCR -> inpainting -> traduccion
 * sobre la pagina actual o todas las paginas, permite seleccionar zonas manuales
 * como ultimo recurso y exporta el resultado en el mismo formato.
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

        // Barra superior en dos filas para que quepa en ventanas pequenas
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

        topBar.getChildren().addAll(mainRow, languageRow);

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

        // Panel derecho desplazable con texto original y traduccion editable
        ScrollPane bubbleScroll = new ScrollPane(this.bubbleList);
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
        sidebar.setPrefWidth(360);
        sidebar.setMinWidth(280);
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

        // Deshabilitamos las acciones hasta que haya un documento cargado
        updateControls();

        // Asignamos las regiones del BorderPane
        this.setTop(topBar);
        this.setCenter(workspace);
        this.setBottom(statusBar);
        BorderPane.setAlignment(statusBar, Pos.CENTER);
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
            rebuildBubblePanel(null);
            updateControls();
            return;
        }
        Page page = pages.get(currentPageIndex);
        // Convertimos la imagen original AWT a JavaFX
        Image fxOriginal = ImageUtils.toFxImage(page.getOriginalImage());
        // Renderizamos la pagina final (imagen limpia + traducciones) igual que al exportar
        BufferedImage rendered = BubbleRenderer.render(page.getDisplayImage(), page.getBubbles());
        Image fxTranslated = ImageUtils.toFxImage(rendered);
        if (fxOriginal == null || fxTranslated == null) {
            originalContainer.getChildren().clear();
            translatedContainer.getChildren().clear();
            originalPane = null;
            translatedPane = null;
            statusLabel.setText("This page could not be displayed.");
            updateControls();
            return;
        }

        // Callback que se ejecuta cuando el usuario edita un globo directamente en la imagen
        Consumer<Bubble> onEdit = bubble -> {
            page.setState(PageState.EDITED);
            markDirty();
            // Refrescamos el render final y el panel lateral con el texto editado
            schedulePreviewRefresh(page);
            rebuildBubblePanel(page);
            statusLabel.setText("Bubble updated.");
            scheduleAutoSave();
        };

        // Imagen original a la izquierda: admite seleccion manual de zonas
        ImageEditorPane original = new ImageEditorPane(fxOriginal, List.of(), null);
        original.bindSize(originalContainer);
        original.setRegionSelectionListener(this::handleManualRegion);
        original.setSelectionEnabled(this.manualSelectionMode && !this.busy);
        this.originalPane = original;
        originalContainer.getChildren().setAll(original);

        // Imagen traducida en el centro: render final + areas transparentes para doble clic
        ImageEditorPane translated = new ImageEditorPane(fxTranslated, page.getBubbles(), onEdit, true);
        translated.bindSize(translatedContainer);
        this.translatedPane = translated;
        translatedContainer.getChildren().setAll(translated);

        // Panel derecho con el texto original y la traduccion editable de cada globo
        rebuildBubblePanel(page);
        updateControls();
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
     * Recalcula la imagen renderizada de la pagina en segundo plano y actualiza la vista.
     * @param page pagina a renderizar
     */
    private void refreshRenderedPreview(Page page) {
        // Cada refresco invalida los renders anteriores aun en curso
        final int generation = ++this.renderGeneration;
        final BufferedImage base = page.getDisplayImage();
        // Copiamos los globos para que el hilo de fondo lea un estado estable
        final List<Bubble> bubbleSnapshot = new ArrayList<>();
        for (Bubble bubble : page.getBubbles()) {
            if (bubble != null) {
                bubbleSnapshot.add(bubble.copy());
            }
        }
        Task<BufferedImage> task = new Task<>() {
            @Override
            protected BufferedImage call() {
                return BubbleRenderer.render(base, bubbleSnapshot);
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
            int index = 0;
            for (Bubble bubble : page.getBubbles()) {
                index++;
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

                // Fila con texto original a la izquierda y traduccion editable al lado
                HBox row = new HBox(8);

                // Bloque del texto original identificado por OCR
                VBox originalBox = new VBox(4);
                originalBox.getStyleClass().add("original-panel");
                originalBox.setMinWidth(108);
                originalBox.setPrefWidth(112);
                originalBox.setMaxWidth(112);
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
                TextArea translationArea = new TextArea(
                        bubble.getTranslatedText() != null ? bubble.getTranslatedText() : "");
                translationArea.getStyleClass().add("translation-area");
                translationArea.setWrapText(true);
                translationArea.setPrefRowCount(3);
                translationArea.setMinHeight(68);
                translationArea.setPrefColumnCount(10);
                translationArea.setMaxWidth(Double.MAX_VALUE);
                translationArea.textProperty().addListener((obs, oldText, newText) -> {
                    if (rebuildingBubblePanel) {
                        return;
                    }
                    // Propagamos la edicion al modelo y al render de vista previa
                    bubble.setTranslatedText(newText);
                    bubble.setEditedByUser(true);
                    page.setState(PageState.EDITED);
                    editedBadge.setVisible(true);
                    editedBadge.setManaged(true);
                    markDirty();
                    schedulePreviewRefresh(page);
                    scheduleAutoSave();
                    statusLabel.setText("Bubble updated.");
                });
                translationBox.getChildren().addAll(translationTitle, translationArea);

                row.getChildren().addAll(originalBox, translationBox);
                card.getChildren().addAll(cardHeader, row);
                bubbleList.getChildren().add(card);
            }
        } finally {
            // La reconstruccion termino: los listeners vuelven a estar activos
            rebuildingBubblePanel = false;
        }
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
     * Ejecuta el pipeline OCR -> inpainting -> traduccion sobre la pagina actual.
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
        // Determinamos los codigos de idioma segun los combos
        final String source = currentSourceCode();
        final String target = currentTargetCode();

        // Mostramos el progreso y bloqueamos acciones mientras se procesa
        setBusy(true, "Translating page " + pageNumber + "...");
        page.setState(PageState.PROCESSING);
        Task<Page> task = new Task<>() {
            @Override
            protected Page call() throws Exception {
                // OCR, inpainting y traduccion se ejecutan fuera del hilo de JavaFX
                return translationController.processImage(page.getOriginalImage(), source, target);
            }
        };
        task.setOnSucceeded(event -> {
            Page processed = task.getValue();
            // Trasladamos los resultados a la pagina actual de la sesion
            page.setCleanedImage(processed.getCleanedImage());
            page.setBubbles(processed.getBubbles());
            page.setState(PageState.APPROVED);
            markDirty();
            // Restauramos los controles y refrescamos la vista en el hilo de UI
            setBusy(false, null);
            showCurrentPage();
            int bubbleCount = page.getBubbles().size();
            if (bubbleCount == 0) {
                statusLabel.setText("No dialogue was found on page " + pageNumber + ".");
            } else {
                statusLabel.setText("Page " + pageNumber + " translated: "
                        + bubbleCount + " bubble(s) ready to review.");
            }
            logger.info("Pagina {} procesada con {} globos", pageNumber, bubbleCount);
            saveProjectAsync(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al procesar la pagina {}: {}", pageNumber,
                    error == null ? "error desconocido" : error.getMessage(), error);
            page.setState(PageState.PENDING);
            setBusy(false, null);
            statusLabel.setText("We couldn't translate this page. Check the selected service and try again.");
        });
        startDaemon(task, "translate-page");
    }

    /**
     * Traduce secuencialmente todas las paginas pendientes del proyecto.
     * Las paginas ya traducidas o editadas se omiten para no retraducirlas.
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
        this.translateAllRunning = true;
        this.translateAllProcessed = 0;
        this.translateAllTotal = pages.size();
        translateNextPending(0, source, target);
    }

    /**
     * Busca la siguiente pagina pendiente y la procesa en segundo plano.
     * @param startIndex indice desde el que buscar
     * @param source codigo de idioma origen
     * @param target codigo de idioma destino
     */
    private void translateNextPending(int startIndex, String source, String target) {
        // Buscamos la siguiente pagina que aun no tenga traduccion
        int nextIndex = -1;
        for (int i = startIndex; i < pages.size(); i++) {
            if (!isPageTranslated(pages.get(i))) {
                nextIndex = i;
                break;
            }
        }
        if (nextIndex < 0) {
            // No quedan paginas pendientes: cerramos la cola correctamente
            finishTranslateAll();
            return;
        }
        final int index = nextIndex;
        final Page page = pages.get(index);
        // Mostramos la pagina que se esta procesando para reflejar el avance
        this.currentPageIndex = index;
        syncProjectPageIndex();
        page.setState(PageState.PROCESSING);
        setBusy(true, "Translating page " + (index + 1) + " of " + pages.size() + "...");
        showCurrentPage();
        Task<Page> task = new Task<>() {
            @Override
            protected Page call() throws Exception {
                return translationController.processImage(page.getOriginalImage(), source, target);
            }
        };
        task.setOnSucceeded(event -> {
            Page processed = task.getValue();
            page.setCleanedImage(processed.getCleanedImage());
            page.setBubbles(processed.getBubbles());
            page.setState(PageState.APPROVED);
            translateAllProcessed++;
            markDirty();
            logger.info("Pagina {} de {} traducida en lote ({} globos)",
                    index + 1, pages.size(), page.getBubbles().size());
            // Refrescamos la pagina actual y continuamos con la siguiente pendiente
            if (index == currentPageIndex) {
                showCurrentPage();
            }
            translateNextPending(index + 1, source, target);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            logger.error("Error al traducir la pagina {} en lote: {}", index + 1,
                    error == null ? "error desconocido" : error.getMessage(), error);
            page.setState(PageState.PENDING);
            this.translateAllRunning = false;
            setBusy(false, null);
            showCurrentPage();
            statusLabel.setText("Translation stopped at page " + (index + 1) + " of " + pages.size()
                    + " (" + translateAllProcessed + " translated). Check the selected service and try again.");
            if (translateAllProcessed > 0) {
                saveProjectAsync(false);
            }
        });
        startDaemon(task, "translate-all");
    }

    /**
     * Finaliza la cola de traduccion de todas las paginas y guarda el proyecto.
     */
    private void finishTranslateAll() {
        this.translateAllRunning = false;
        int processed = this.translateAllProcessed;
        setBusy(false, null);
        showCurrentPage();
        if (processed == 0) {
            statusLabel.setText("All pages are already translated.");
        } else {
            statusLabel.setText("Translated " + processed + " page(s). Showing page "
                    + (currentPageIndex + 1) + " of " + pages.size() + ".");
        }
        if (processed > 0) {
            saveProjectAsync(false);
        }
        logger.info("Traduccion en lote completada: {} pagina(s) procesadas de {}", processed, pages.size());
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
            // Conservamos los globos existentes y actualizamos solo la imagen limpia y la lista
            page.setCleanedImage(result.getCleanedImage());
            page.setBubbles(result.getBubbles());
            page.setState(PageState.EDITED);
            markDirty();
            setBusy(false, null);
            showCurrentPage();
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
            setBusy(false, null);
            statusLabel.setText("We couldn't process that area. Try a larger selection around the text "
                    + "or check the selected service.");
        });
        startDaemon(task, "manual-region");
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
        // Copiamos la lista para que el hilo de fondo trabaje con una vista estable
        final List<Page> pagesToExport = new ArrayList<>(pages);
        setBusy(true, "Preparing export...");
        Task<Integer> task = new Task<>() {
            @Override
            protected Integer call() throws Exception {
                // Recolectamos la imagen final de cada pagina (limpia + traducciones)
                List<BufferedImage> outputPages = new ArrayList<>();
                for (Page page : pagesToExport) {
                    outputPages.add(BubbleRenderer.render(page.getDisplayImage(), page.getBubbles()));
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
     * Habilita o deshabilita botones segun el estado de la sesion de edicion.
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
