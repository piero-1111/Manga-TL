package com.mangatl.ui.screens;

import com.mangatl.config.AppConfig;
import com.mangatl.controllers.ScreenController;
import com.mangatl.models.ProjectSummary;
import com.mangatl.models.User;
import com.mangatl.services.AuthService;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.OllamaModelService;
import com.mangatl.services.ProjectStore;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/**
 * MainScreen es el panel principal de escritorio tras iniciar sesion.
 * Presenta una barra lateral de navegacion, el estado de los motores de
 * traduccion y OCR, el estado de los servicios locales y accesos directos
 * al editor y a cada seccion de ajustes.
 */
public class MainScreen extends BorderPane {

    // Referencia al controlador de pantallas para navegar desde la barra lateral
    private final ScreenController screenController;
    // Configuracion activa de la aplicacion
    private final AppConfig config;
    // Cliente Flask para comprobar el microservidor local
    private final FlaskClient flaskClient;
    // Almacen de proyectos guardados para listar y reanudar trabajo previo
    private final ProjectStore projectStore;

    // Etiquetas de estado actualizadas en segundo plano
    private Label ollamaStatusLabel;
    private Label flaskStatusLabel;
    // Contenedor donde se listan los proyectos recientes guardados
    private final VBox projectsBox;

    /**
     * Construye el panel principal con barra lateral y tarjetas de estado.
     * @param screenController controlador de navegacion entre pantallas
     */
    public MainScreen(ScreenController screenController) {
        // Guardamos las dependencias disponibles
        this.screenController = screenController;
        this.config = AppConfig.get();
        this.flaskClient = screenController == null ? null : screenController.getFlaskClient();
        // Preparamos el almacen de proyectos y su contenedor visual
        this.projectStore = new ProjectStore();
        this.projectsBox = new VBox(10);
        // Fondo general del panel principal
        this.getStyleClass().add("dashboard-root");

        // Barra lateral fija de navegacion (estilo aplicacion de escritorio)
        this.setLeft(createSidebar());

        // Encabezado y contenido central desplazable
        BorderPane mainArea = new BorderPane();
        mainArea.getStyleClass().add("main-area");
        mainArea.setTop(createHeader());
        mainArea.setCenter(createScrollableBody());
        this.setCenter(mainArea);

        // Cargamos proyectos recientes y comprobamos servicios sin bloquear la interfaz
        refreshProjectsAsync();
        refreshServiceStatusAsync();
    }

    /**
     * Crea la barra lateral con marca, navegacion y datos de la sesion.
     * @return VBox de la barra lateral
     */
    private VBox createSidebar() {
        // Contenedor vertical de ancho fijo
        VBox sidebar = new VBox(6);
        sidebar.getStyleClass().add("app-sidebar");
        sidebar.setPrefWidth(210);
        sidebar.setMinWidth(190);
        sidebar.setMaxWidth(230);

        // Cabecera de marca
        Label markLabel = new Label("MT");
        markLabel.getStyleClass().add("brand-mark");
        Label brandLabel = new Label("MangaTL");
        brandLabel.getStyleClass().add("brand-title");
        HBox brandRow = new HBox(10, markLabel, brandLabel);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        brandRow.getStyleClass().add("sidebar-brand");

        // Etiqueta de seccion de navegacion
        Label navTitle = new Label("WORKSPACE");
        navTitle.getStyleClass().add("field-label");
        VBox.setMargin(navTitle, new Insets(18, 0, 4, 2));

        // Boton activo del panel principal
        Button workspaceButton = createNavButton("Workspace", true);
        workspaceButton.setOnAction(event -> this.screenController.showMainScreen());

        // Acceso directo a los ajustes (el boton directo al editor se retiro:
        // los proyectos se abren desde el workspace o con New Project)
        Button settingsButton = createNavButton("Settings", false);
        settingsButton.setOnAction(event -> this.screenController.showSettingsScreen());

        // Espaciador que empuja la sesion al pie de la barra lateral
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        // Datos de la sesion actual
        AuthService authService = this.screenController == null ? null : this.screenController.getAuthService();
        User currentUser = authService == null ? null : authService.getCurrentUser();
        String email = currentUser != null && currentUser.getEmail() != null
                ? currentUser.getEmail() : "Local session";
        String plan = currentUser != null && currentUser.getPlan() != null
                ? currentUser.getPlan() + " plan" : "Local MVP";

        Label avatarLabel = new Label(email.isEmpty() ? "U" : email.substring(0, 1).toUpperCase());
        avatarLabel.getStyleClass().add("avatar-badge");
        Label userEmailLabel = new Label(email);
        userEmailLabel.getStyleClass().add("sidebar-user-email");
        userEmailLabel.setMaxWidth(140);
        Label userPlanLabel = new Label(plan);
        userPlanLabel.getStyleClass().add("hint-label");
        VBox userText = new VBox(1, userEmailLabel, userPlanLabel);
        HBox userRow = new HBox(9, avatarLabel, userText);
        userRow.setAlignment(Pos.CENTER_LEFT);
        userRow.getStyleClass().add("sidebar-user");

        // Boton para cerrar la sesion actual
        Button logoutButton = createNavButton("Log out", false);
        logoutButton.getStyleClass().add("nav-button-danger");
        logoutButton.setOnAction(event -> this.screenController.logout());

        sidebar.getChildren().addAll(brandRow, navTitle, workspaceButton, settingsButton,
                spacer, userRow, logoutButton);
        return sidebar;
    }

    /**
     * Crea un boton de navegacion lateral con estilo activo o normal.
     * @param text texto del boton
     * @param active true si representa la pantalla actual
     * @return Button estilizado
     */
    private Button createNavButton(String text, boolean active) {
        Button button = new Button(text);
        button.getStyleClass().add("nav-button");
        if (active) {
            button.getStyleClass().add("nav-button-active");
        }
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        return button;
    }

    /**
     * Crea el encabezado del area principal con el titulo y la accion principal.
     * @return HBox del encabezado
     */
    private HBox createHeader() {
        // Titulo de la vista actual
        Label titleLabel = new Label("Workspace");
        titleLabel.getStyleClass().add("main-header-title");
        Label subtitleLabel = new Label("Projects and translation setup");
        subtitleLabel.getStyleClass().add("muted");
        VBox titleBox = new VBox(1, titleLabel, subtitleLabel);

        // Espaciador para alinear las acciones a la derecha
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Boton principal para iniciar un proyecto nuevo
        Button newProjectButton = new Button("New Project");
        newProjectButton.getStyleClass().addAll("button", "button-primary");
        newProjectButton.setOnAction(event -> this.screenController.showEditorScreen());

        HBox header = new HBox(12, titleBox, spacer, newProjectButton);
        header.getStyleClass().add("top-bar");
        header.setAlignment(Pos.CENTER_LEFT);
        return header;
    }

    /**
     * Crea el cuerpo desplazable con las tarjetas de estado.
     * @return ScrollPane con el contenido del panel
     */
    private ScrollPane createScrollableBody() {
        // Contenedor vertical del contenido
        VBox body = new VBox(16);
        body.setPadding(new Insets(22, 24, 26, 24));

        // Seccion de proyectos recientes para guardar y reanudar trabajo
        Label projectsTitle = new Label("Projects");
        projectsTitle.getStyleClass().add("section-title");
        Label projectsHint = new Label(
                "Continue a saved project where you left off, or start a new one from the top-right button.");
        projectsHint.getStyleClass().add("muted");
        projectsHint.setWrapText(true);
        this.projectsBox.getStyleClass().add("projects-list");
        this.projectsBox.getChildren().add(loadingProjectCard());

        // Titulo de la seccion de estado
        Label sectionTitle = new Label("Overview");
        sectionTitle.getStyleClass().add("section-title");
        Label sectionHint = new Label(
                "Everything you need to start translating. Change any option here without leaving the app.");
        sectionHint.getStyleClass().add("muted");
        sectionHint.setWrapText(true);

        // Tarjetas en FlowPane para que se acomoden al ancho de la ventana
        FlowPane cards = new FlowPane(14, 14,
                createTranslationCard(),
                createLocalAiCard(),
                createOcrCard(),
                createApiKeysCard(),
                createSecurityCard(),
                createLanguagesCard());
        cards.setPrefWrapLength(860);

        body.getChildren().addAll(projectsTitle, projectsHint, this.projectsBox, sectionTitle, sectionHint, cards);

        // ScrollPane para ventanas pequenas
        ScrollPane scroll = new ScrollPane(body);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("dashboard-scroll");
        return scroll;
    }

    /**
     * Crea la tarjeta de estado del motor de traduccion activo.
     * @return VBox estilizada como tarjeta
     */
    private VBox createTranslationCard() {
        // Nombre legible del proveedor configurado
        String provider = this.config.getTranslationProviderName();
        String title;
        String detail;
        String buttonText;
        String section;
        switch (provider) {
            case "claude":
                title = "Claude";
                detail = "Cloud translation · Key " + (this.config.getAnthropicApiKey().isEmpty() ? "not added" : "ready");
                buttonText = "Manage";
                section = SettingsScreen.SECTION_API_KEYS;
                break;
            case "gemini":
                title = "Gemini";
                detail = "Cloud translation · Key " + (this.config.getGeminiApiKey().isEmpty() ? "not added" : "ready");
                buttonText = "Manage";
                section = SettingsScreen.SECTION_API_KEYS;
                break;
            case "deepl":
                title = "DeepL";
                detail = "Cloud translation · Key " + (this.config.getDeepLApiKey().isEmpty() ? "not added" : "ready");
                buttonText = "Manage";
                section = SettingsScreen.SECTION_API_KEYS;
                break;
            case "google":
                title = "Google Cloud";
                detail = "Cloud translation · Key " + (this.config.getGoogleApiKey().isEmpty() ? "not added" : "ready");
                buttonText = "Manage";
                section = SettingsScreen.SECTION_API_KEYS;
                break;
            case "ollama":
            default:
                title = "Local AI";
                detail = "Free on this computer · " + this.config.getOllamaModel();
                buttonText = "Choose model";
                section = SettingsScreen.SECTION_LOCAL_AI;
                break;
        }
        return createStatusCard("TRANSLATION", title, detail,
                "Change translation", section, false);
    }

    /**
     * Crea la tarjeta de estado de Ollama con comprobacion en vivo.
     * @return VBox estilizada como tarjeta
     */
    private VBox createLocalAiCard() {
        // Modelo configurado actualmente para traduccion local
        String model = this.config.getOllamaModel();
        VBox card = new VBox(8);
        card.getStyleClass().add("dash-card");

        Label title = new Label("LOCAL AI");
        title.getStyleClass().add("field-label");
        Label value = new Label(model);
        value.getStyleClass().add("dash-card-value");
        value.setWrapText(true);
        this.ollamaStatusLabel = new Label("Checking local AI...");
        this.ollamaStatusLabel.getStyleClass().add("muted");
        this.ollamaStatusLabel.setWrapText(true);

        Button button = new Button("Choose model");
        button.getStyleClass().add("button-secondary");
        button.setOnAction(event -> this.screenController.showSettingsScreen(SettingsScreen.SECTION_LOCAL_AI));

        card.getChildren().addAll(title, value, this.ollamaStatusLabel, button);
        return card;
    }

    /**
     * Crea la tarjeta de estado del motor de OCR.
     * @return VBox estilizada como tarjeta
     */
    private VBox createOcrCard() {
        // Traducimos el codigo del proveedor a un nombre legible
        String provider = this.config.getOcrProviderName();
        String title;
        switch (provider) {
            case "google":
                title = "Google Cloud Vision";
                break;
            case "azure":
                title = "Azure AI Vision";
                break;
            case "flask":
            default:
                title = "Built-in reader";
                break;
        }
        VBox card = new VBox(8);
        card.getStyleClass().add("dash-card");
        Label titleLabel = new Label("TEXT RECOGNITION");
        titleLabel.getStyleClass().add("field-label");
        Label valueLabel = new Label(title);
        valueLabel.getStyleClass().add("dash-card-value");
        valueLabel.setWrapText(true);
        this.flaskStatusLabel = new Label("Checking built-in reader...");
        this.flaskStatusLabel.getStyleClass().add("muted");
        this.flaskStatusLabel.setWrapText(true);
        Button button = new Button("Reader settings");
        button.getStyleClass().add("button-secondary");
        button.setOnAction(event -> this.screenController.showSettingsScreen(SettingsScreen.SECTION_OCR));
        card.getChildren().addAll(titleLabel, valueLabel, this.flaskStatusLabel, button);
        return card;
    }

    /**
     * Crea la tarjeta de estado de las claves API de pago.
     * @return VBox estilizada como tarjeta
     */
    private VBox createApiKeysCard() {
        // Resumen de claves configuradas sin mostrar su contenido
        boolean deepL = !this.config.getDeepLApiKey().isEmpty();
        boolean google = !this.config.getGoogleApiKey().isEmpty();
        boolean azure = !this.config.getAzureApiKey().isEmpty();
        boolean anthropic = !this.config.getAnthropicApiKey().isEmpty();
        boolean gemini = !this.config.getGeminiApiKey().isEmpty();
        boolean any = deepL || google || azure || anthropic || gemini;
        String summary = any
                ? "You have keys ready for cloud services."
                : "Optional. Add a key only if you choose a cloud service.";
        return createStatusCard("CLOUD SERVICES", any ? "Ready to use" : "Not configured", summary,
                "Manage services", SettingsScreen.SECTION_API_KEYS, false);
    }

    /**
     * Crea la tarjeta de estado de la seguridad local.
     * @return VBox estilizada como tarjeta
     */
    private VBox createSecurityCard() {
        // Indicamos si el usuario ya definio una contrasena personalizada
        boolean customPassword = this.config.hasCustomPassword();
        String value = customPassword ? "Your own password" : "Default password";
        String detail = customPassword
                ? "Your app is protected with your personal password."
                : "Set your own password for extra privacy.";
        return createStatusCard("SECURITY", value, detail,
                "Change password", SettingsScreen.SECTION_SECURITY, !customPassword);
    }

    /**
     * Crea la tarjeta con el par de idiomas por defecto.
     * @return VBox estilizada como tarjeta
     */
    private VBox createLanguagesCard() {
        // Convertimos los codigos a nombres legibles
        String source = "ko".equalsIgnoreCase(this.config.getDefaultSourceLanguage()) ? "Korean" : "Japanese";
        String target = "en".equalsIgnoreCase(this.config.getDefaultTargetLanguage()) ? "English" : "Spanish";
        return createStatusCard("DEFAULT LANGUAGES", source + " → " + target,
                "Used when you open the editor. You can still change it per page.",
                "Change languages", SettingsScreen.SECTION_TRANSLATION, false);
    }

    /**
     * Carga en segundo plano los proyectos guardados y actualiza la lista.
     */
    private void refreshProjectsAsync() {
        // Leemos solo los resumenes para no cargar imagenes en la pantalla principal
        Task<List<ProjectSummary>> task = new Task<>() {
            @Override
            protected List<ProjectSummary> call() throws Exception {
                return MainScreen.this.projectStore.listSummaries();
            }
        };
        task.setOnSucceeded(event -> renderProjects(task.getValue()));
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            StringBuilder detail = new StringBuilder("We couldn't read your saved projects.");
            if (error != null && error.getMessage() != null) {
                detail.append(" ").append(error.getMessage());
            }
            renderProjectMessage("Projects unavailable", detail.toString());
        });
        Thread thread = new Thread(task, "projects-list");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Construye la tarjeta temporal que se ve mientras se leen los proyectos.
     * @return tarjeta de carga
     */
    private VBox loadingProjectCard() {
        // Reutilizamos el estilo de proyecto para evitar saltos visuales
        return createProjectMessageCard("Loading projects...", "Reading your saved work.");
    }

    /**
     * Sustituye la lista de proyectos por un mensaje centrado.
     * @param title titulo del mensaje
     * @param detail texto descriptivo
     */
    private void renderProjectMessage(String title, String detail) {
        this.projectsBox.getChildren().setAll(createProjectMessageCard(title, detail));
    }

    /**
     * Crea una tarjeta sencilla de mensaje para la seccion de proyectos.
     * @param title titulo del mensaje
     * @param detail texto descriptivo
     * @return VBox estilizada
     */
    private VBox createProjectMessageCard(String title, String detail) {
        // Tarjeta vacia con dos lineas de texto
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("dash-card-value");
        Label detailLabel = new Label(detail);
        detailLabel.getStyleClass().add("hint-label");
        detailLabel.setWrapText(true);
        VBox card = new VBox(4, titleLabel, detailLabel);
        card.getStyleClass().add("project-card");
        return card;
    }

    /**
     * Muestra la lista de proyectos recientes o un estado vacio.
     * @param summaries resumenes devueltos por ProjectStore
     */
    private void renderProjects(List<ProjectSummary> summaries) {
        // Limpiamos la tarjeta de carga
        this.projectsBox.getChildren().clear();
        if (summaries == null || summaries.isEmpty()) {
            renderProjectMessage("No saved projects yet",
                    "Load a manga from a new project. Your pages, translations and manual edits "
                            + "will be saved automatically so you can resume later.");
            return;
        }
        // Creamos una tarjeta por cada proyecto ordenado por fecha
        for (ProjectSummary summary : summaries) {
            this.projectsBox.getChildren().add(createProjectCard(summary));
        }
    }

    /**
     * Crea la tarjeta de un proyecto con acciones para reanudar o eliminar.
     * @param summary resumen del proyecto
     * @return VBox de la tarjeta
     */
    private VBox createProjectCard(ProjectSummary summary) {
        // Nombre y progreso de traduccion
        Label nameLabel = new Label(summary.getName());
        nameLabel.getStyleClass().add("project-name");
        nameLabel.setWrapText(true);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label progressBadge = new Label(summary.getTranslatedPages() + " / "
                + summary.getPageCount() + " pages translated");
        progressBadge.getStyleClass().add("count-badge");

        HBox header = new HBox(10, nameLabel, spacer, progressBadge);
        header.setAlignment(Pos.CENTER_LEFT);

        // Detalle del archivo, idiomas y fecha de ultima edicion
        String sourceName = summary.getSourceFileName() != null && !summary.getSourceFileName().isEmpty()
                ? summary.getSourceFileName() : "Saved pages";
        String languages = languageName(summary.getSourceLanguage()) + "  ->  "
                + languageName(summary.getTargetLanguage());
        DateFormat dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        String updated = "Last saved " + dateFormat.format(new Date(summary.getUpdatedAt()));
        Label metaLabel = new Label(sourceName + "  |  " + languages);
        metaLabel.getStyleClass().add("project-meta");
        metaLabel.setWrapText(true);
        Label dateLabel = new Label(updated);
        dateLabel.getStyleClass().add("hint-label");

        // Acciones principales del proyecto
        Button resumeButton = new Button("Resume");
        resumeButton.getStyleClass().addAll("button", "button-primary");
        resumeButton.setOnAction(event -> this.screenController.showEditorScreen(summary.getId()));
        Button deleteButton = new Button("Delete");
        deleteButton.getStyleClass().addAll("button", "button-ghost");
        deleteButton.setOnAction(event -> confirmDeleteProject(summary));
        HBox actions = new HBox(8, resumeButton, deleteButton);
        actions.setAlignment(Pos.CENTER_LEFT);

        // Agrupamos los textos a la izquierda y las acciones a la derecha
        VBox info = new VBox(3, metaLabel, dateLabel);
        HBox.setHgrow(info, Priority.ALWAYS);
        HBox body = new HBox(14, info, actions);
        body.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(10, header, body);
        card.getStyleClass().add("project-card");
        return card;
    }

    /**
     * Pide confirmacion y elimina un proyecto guardado.
     * @param summary proyecto a eliminar
     */
    private void confirmDeleteProject(ProjectSummary summary) {
        // Confirmacion explicita para evitar borrados accidentales
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Delete project");
        alert.setHeaderText("Delete \"" + summary.getName() + "\"?");
        alert.setContentText("This removes the saved pages and translations from this project. "
                + "The original manga file is not touched.");
        alert.showAndWait().filter(ButtonType.OK::equals).ifPresent(button -> {
            // El borrado se ejecuta fuera del hilo de UI
            Task<Void> task = new Task<>() {
                @Override
                protected Void call() throws Exception {
                    MainScreen.this.projectStore.delete(summary.getId());
                    return null;
                }
            };
            task.setOnSucceeded(event -> refreshProjectsAsync());
            task.setOnFailed(event -> {
                Throwable error = task.getException();
                Alert failure = new Alert(Alert.AlertType.ERROR);
                failure.setTitle("Delete failed");
                failure.setHeaderText("We couldn't delete this project");
                failure.setContentText(error == null || error.getMessage() == null
                        ? "Please try again." : error.getMessage());
                failure.showAndWait();
            });
            Thread thread = new Thread(task, "projects-delete");
            thread.setDaemon(true);
            thread.start();
        });
    }

    /**
     * Convierte un codigo de idioma en un nombre legible para la UI.
     * @param code codigo "ja", "ko", "es" o "en"
     * @return nombre en ingles del idioma
     */
    private static String languageName(String code) {
        // Cobertura de los pares soportados por la aplicacion
        if (code == null) {
            return "Unknown";
        }
        switch (code.trim().toLowerCase()) {
            case "ja":
                return "Japanese";
            case "ko":
                return "Korean";
            case "es":
                return "Spanish";
            case "en":
                return "English";
            default:
                return code;
        }
    }

    /**
     * Crea una tarjeta de estado generica con accion a una seccion de ajustes.
     * @param eyebrow etiqueta superior en mayusculas
     * @param value valor principal
     * @param detail texto descriptivo
     * @param buttonText texto del boton
     * @param settingsSection seccion a abrir
     * @param warn true si conviene resaltar el aviso
     * @return VBox estilizada como tarjeta
     */
    private VBox createStatusCard(String eyebrow, String value, String detail,
                                  String buttonText, String settingsSection, boolean warn) {
        // Contenedor de tarjeta
        VBox card = new VBox(8);
        card.getStyleClass().add("dash-card");

        // Etiqueta superior y valor principal
        Label eyebrowLabel = new Label(eyebrow);
        eyebrowLabel.getStyleClass().add("field-label");
        Label valueLabel = new Label(value);
        valueLabel.getStyleClass().add("dash-card-value");
        valueLabel.setWrapText(true);
        Label detailLabel = new Label(detail);
        detailLabel.getStyleClass().add(warn ? "status-offline" : "hint-label");
        detailLabel.setWrapText(true);

        // Boton que abre la seccion correspondiente de Ajustes
        Button button = new Button(buttonText);
        button.getStyleClass().add("button-secondary");
        button.setOnAction(event -> this.screenController.showSettingsScreen(settingsSection));

        card.getChildren().addAll(eyebrowLabel, valueLabel, detailLabel, button);
        return card;
    }

    /**
     * Comprueba Ollama y Flask en hilos daemon y actualiza el estado visual.
     */
    private void refreshServiceStatusAsync() {
        // Comprobacion de Ollama
        OllamaModelService ollamaService = new OllamaModelService(this.config);
        Task<List<String>> ollamaTask = new Task<>() {
            @Override
            protected List<String> call() throws Exception {
                return ollamaService.listInstalledModels();
            }
        };
        ollamaTask.setOnSucceeded(event -> {
            List<String> installed = ollamaTask.getValue();
            if (this.ollamaStatusLabel != null) {
                this.ollamaStatusLabel.setText("Ready · " + installed.size() + " model(s) available");
                setOnlineStyle(this.ollamaStatusLabel, true);
            }
        });
        ollamaTask.setOnFailed(event -> {
            if (this.ollamaStatusLabel != null) {
                this.ollamaStatusLabel.setText("Not installed. You can still use the built-in tools.");
                setOnlineStyle(this.ollamaStatusLabel, false);
            }
        });
        Thread ollamaThread = new Thread(ollamaTask, "ollama-status");
        ollamaThread.setDaemon(true);
        ollamaThread.start();

        // Comprobacion de Flask si el cliente esta disponible
        if (this.flaskClient != null) {
            Task<Boolean> flaskTask = new Task<>() {
                @Override
                protected Boolean call() {
                    return MainScreen.this.flaskClient.checkHealth();
                }
            };
            flaskTask.setOnSucceeded(event -> {
                if (this.flaskStatusLabel != null) {
                    boolean online = Boolean.TRUE.equals(flaskTask.getValue());
                    this.flaskStatusLabel.setText(online ? "Ready" : "Not available right now");
                    setOnlineStyle(this.flaskStatusLabel, online);
                }
            });
            flaskTask.setOnFailed(event -> {
                if (this.flaskStatusLabel != null) {
                    this.flaskStatusLabel.setText("Not available right now");
                    setOnlineStyle(this.flaskStatusLabel, false);
                }
            });
            Thread flaskThread = new Thread(flaskTask, "flask-status");
            flaskThread.setDaemon(true);
            flaskThread.start();
        } else if (this.flaskStatusLabel != null) {
            Platform.runLater(() -> {
                this.flaskStatusLabel.setText("Not available right now");
                setOnlineStyle(this.flaskStatusLabel, false);
            });
        }
    }

    /**
     * Aplica el estilo de estado en linea o sin conexion a una etiqueta.
     * @param label etiqueta a actualizar
     * @param online true para estado correcto
     */
    private void setOnlineStyle(Label label, boolean online) {
        label.getStyleClass().removeAll("status-online", "status-offline", "muted");
        label.getStyleClass().add(online ? "status-online" : "status-offline");
    }
}
