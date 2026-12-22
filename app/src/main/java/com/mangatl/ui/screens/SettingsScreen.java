package com.mangatl.ui.screens;

import com.mangatl.config.AppConfig;
import com.mangatl.controllers.ScreenController;
import com.mangatl.providers.translation.LocalModelCatalog;
import com.mangatl.providers.translation.LocalModelInfo;
import com.mangatl.security.PasswordHasher;
import com.mangatl.services.AuthService;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.OllamaModelService;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * SettingsScreen es el panel de preferencias de escritorio de MangaTL.
 * Permite configurar desde la propia aplicacion el motor de traduccion
 * (Ollama local o APIs de pago), los modelos gratuitos recomendados,
 * las claves API, el motor de OCR y la contrasena local.
 * Los cambios se guardan en el archivo de configuracion del usuario con
 * permisos restringidos y se aplican en vivo sin reiniciar la aplicacion.
 */
public class SettingsScreen extends BorderPane {

    // Logger para registrar acciones de configuracion sin exponer secretos
    private static final Logger logger = LoggerFactory.getLogger(SettingsScreen.class);

    // Identificadores de secciones usados por la navegacion lateral
    public static final String SECTION_TRANSLATION = "translation";
    public static final String SECTION_LOCAL_AI = "local-ai";
    public static final String SECTION_API_KEYS = "api-keys";
    public static final String SECTION_OCR = "ocr";
    public static final String SECTION_SECURITY = "security";

    // Referencia al controlador de pantallas para navegar de vuelta
    private final ScreenController screenController;
    // Cliente Flask para probar la conexion con el microservidor local
    private final FlaskClient flaskClient;
    // Configuracion compartida de la aplicacion
    private final AppConfig config;
    // Servicio de autenticacion para cambiar la contrasena local
    private final AuthService authService;

    // Contenedor con desplazamiento donde se muestra la seccion activa
    private ScrollPane sectionScroll;
    // Botones de navegacion lateral indexados por seccion
    private final Map<String, ToggleButton> navButtons = new LinkedHashMap<>();
    // Secciones construidas para navegar entre ellas sin reconstruir la vista
    private Map<String, VBox> builtSections = new LinkedHashMap<>();
    // Ultima lista de modelos instalados detectada en Ollama
    private List<String> lastInstalledModels = new ArrayList<>();
    // Etiqueta inferior con el resultado de la ultima accion
    private Label settingsStatusLabel;

    // Controles de la seccion de traduccion general
    private ComboBox<Choice> translationProviderCombo;
    private ComboBox<Choice> sourceLanguageCombo;
    private ComboBox<Choice> targetLanguageCombo;

    // Controles de la seccion de IA local (Ollama)
    private TextField ollamaUrlField;
    private ComboBox<LocalModelInfo> recommendedModelCombo;
    private ComboBox<String> activeModelCombo;
    private Label modelDescriptionLabel;
    private Label ollamaStatusLabel;
    private Label installedModelsLabel;
    private Button testOllamaButton;
    private Button pullModelButton;
    private ProgressBar pullProgress;
    private Label pullStatusLabel;

    // Controles de la seccion de claves API
    private SecretField deepLKeyField;
    private SecretField googleKeyField;
    private SecretField anthropicKeyField;
    private SecretField geminiKeyField;
    private Label deepLKeyStatus;
    private Label googleKeyStatus;
    private Label anthropicKeyStatus;
    private Label geminiKeyStatus;
    private final List<SecretField> revealableFields = new ArrayList<>();

    // Controles de la seccion de OCR
    private ComboBox<Choice> ocrProviderCombo;
    private TextField azureEndpointField;
    private SecretField azureKeyField;
    private Label azureKeyStatus;
    private Button testFlaskButton;
    private Label flaskStatusLabel;

    // Controles de la seccion de seguridad
    private Label passwordStateLabel;
    private PasswordField currentPasswordField;
    private PasswordField newPasswordField;
    private PasswordField confirmPasswordField;
    private Label passwordFormStatus;

    /**
     * Opcion con codigo interno y etiqueta visible usada en los ComboBox.
     */
    private static final class Choice {
        // Codigo persistido en la configuracion
        private final String code;
        // Texto mostrado al usuario
        private final String label;

        /**
         * Crea una opcion de seleccion.
         * @param code codigo interno
         * @param label etiqueta visible
         */
        private Choice(String code, String label) {
            this.code = code;
            this.label = label;
        }

        /**
         * Devuelve la etiqueta visible en el desplegable.
         * @return etiqueta de la opcion
         */
        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Campo de secreto enmascarado por defecto con opcion de revelar su contenido.
     */
    private final class SecretField extends StackPane {
        // Campo enmascarado usado cuando el secreto esta oculto
        private final PasswordField maskedField = new PasswordField();
        // Campo visible usado cuando el usuario decide mostrar el secreto
        private final TextField plainField = new TextField();

        /**
         * Crea un campo de secreto con estilo coherente y texto inicial.
         * @param initialValue valor inicial (puede ser cadena vacia)
         * @param prompt texto de ayuda cuando el campo esta vacio
         */
        private SecretField(String initialValue, String prompt) {
            // Configuramos ambos campos con el mismo estilo y texto sincronizado
            maskedField.setText(initialValue == null ? "" : initialValue);
            maskedField.setPromptText(prompt);
            plainField.setText(initialValue == null ? "" : initialValue);
            plainField.setPromptText(prompt);
            maskedField.setMaxWidth(Double.MAX_VALUE);
            plainField.setMaxWidth(Double.MAX_VALUE);
            // Mantenemos ambos textos sincronizados en las dos direcciones
            plainField.textProperty().bindBidirectional(maskedField.textProperty());
            // Inicialmente el secreto esta oculto
            plainField.setVisible(false);
            plainField.setManaged(false);
            plainField.setPromptText(prompt);
            // El StackPane ocupa todo el ancho disponible
            setMaxWidth(Double.MAX_VALUE);
            getChildren().addAll(maskedField, plainField);
            // Registramos el campo para el boton global de mostrar secretos
            revealableFields.add(this);
        }

        /**
         * Obtiene el valor actual del campo.
         * @return texto introducido
         */
        private String getText() {
            return maskedField.getText();
        }

        /**
         * Alterna entre mostrar y ocultar el contenido.
         * @param revealed true para mostrar el texto en claro
         */
        private void setRevealed(boolean revealed) {
            // Intercambiamos visibilidad y gestion para conservar el layout
            maskedField.setVisible(!revealed);
            maskedField.setManaged(!revealed);
            plainField.setVisible(revealed);
            plainField.setManaged(revealed);
        }
    }

    /**
     * Construye la pantalla de ajustes abriendo la seccion de traduccion.
     * @param screenController controlador de navegacion
     * @param flaskClient cliente para verificar la salud de Flask
     */
    public SettingsScreen(ScreenController screenController, FlaskClient flaskClient) {
        // Delegamos en el constructor con seccion inicial por defecto
        this(screenController, flaskClient, SECTION_TRANSLATION);
    }

    /**
     * Construye la pantalla de ajustes con una seccion inicial concreta.
     * @param screenController controlador de navegacion
     * @param flaskClient cliente para verificar la salud de Flask
     * @param initialSection identificador de la seccion inicial
     */
    public SettingsScreen(ScreenController screenController, FlaskClient flaskClient, String initialSection) {
        // Guardamos las dependencias recibidas
        this.screenController = screenController;
        this.flaskClient = flaskClient;
        this.config = AppConfig.get();
        this.authService = screenController == null ? null : screenController.getAuthService();
        // Fondo general de la ventana de ajustes
        this.getStyleClass().add("dashboard-root");

        // Barra superior con navegacion, titulo y boton de guardado
        this.setTop(createTopBar());

        // Mapa de secciones construidas una sola vez
        Map<String, VBox> sections = buildSections();
        // Navegacion lateral con estilo de aplicacion de escritorio
        VBox nav = createNavigation();
        // Panel desplazable con la seccion activa
        this.sectionScroll = new ScrollPane();
        this.sectionScroll.setFitToWidth(true);
        this.sectionScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        this.sectionScroll.getStyleClass().add("settings-scroll");
        HBox.setHgrow(this.sectionScroll, Priority.ALWAYS);

        // Contenedor central con navegacion a la izquierda y contenido a la derecha
        HBox body = new HBox(nav, this.sectionScroll);
        body.getStyleClass().add("settings-layout");
        body.setMinHeight(0);
        this.setCenter(body);

        // Barra inferior con el resultado de acciones y la ruta de configuracion
        this.setBottom(createBottomBar());

        // Mostramos la seccion solicitada o la general si el identificador no existe
        String target = sections.containsKey(initialSection) ? initialSection : SECTION_TRANSLATION;
        showSection(target, sections);
        // Precargamos el estado de Ollama y Flask en segundo plano si es posible
        refreshLocalServicesAsync();
    }

    /**
     * Crea la barra superior con boton Volver, marca y boton Guardar.
     * @return HBox de la barra superior
     */
    private HBox createTopBar() {
        // Contenedor principal de la barra
        HBox topBar = new HBox(10);
        topBar.getStyleClass().add("top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);

        // Boton Back que regresa al panel principal
        Button backButton = new Button("Back");
        backButton.getStyleClass().add("button-ghost");
        backButton.setOnAction(event -> this.screenController.showMainScreen());

        // Marca y titulo de la seccion activa
        Label markLabel = new Label("MT");
        markLabel.getStyleClass().add("brand-mark");
        Label brandLabel = new Label("MangaTL");
        brandLabel.getStyleClass().add("brand-title");
        Label titleLabel = new Label("Settings");
        titleLabel.getStyleClass().add("muted");

        // Espaciador flexible para alinear las acciones a la derecha
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Boton principal para guardar y aplicar toda la configuracion
        Button saveButton = new Button("Save changes");
        saveButton.getStyleClass().add("button-primary");
        saveButton.setOnAction(event -> handleSave());

        topBar.getChildren().addAll(backButton, markLabel, brandLabel, titleLabel, spacer, saveButton);
        return topBar;
    }

    /**
     * Crea la barra inferior con el mensaje de estado de la ultima accion.
     * @return HBox de la barra inferior
     */
    private HBox createBottomBar() {
        // Mensaje de estado de la ultima accion
        this.settingsStatusLabel = new Label("Your settings are saved privately on this computer.");
        this.settingsStatusLabel.getStyleClass().add("status-text");
        this.settingsStatusLabel.setMaxWidth(Double.MAX_VALUE);
        this.settingsStatusLabel.setMinWidth(0);
        HBox.setHgrow(this.settingsStatusLabel, Priority.ALWAYS);

        // Barra con fondo y borde coherentes con el resto de la aplicacion
        HBox bar = new HBox(12, this.settingsStatusLabel);
        bar.getStyleClass().add("status-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    /**
     * Crea la navegacion lateral de secciones de ajustes.
     * @return VBox con los botones de categoria
     */
    private VBox createNavigation() {
        // Contenedor estrecho alineado a la izquierda
        VBox nav = new VBox(6);
        nav.getStyleClass().add("settings-nav");
        nav.setPrefWidth(200);
        nav.setMinWidth(170);
        nav.setMaxWidth(220);

        // Etiqueta de titulo de la barra lateral
        Label navTitle = new Label("PREFERENCES");
        navTitle.getStyleClass().add("field-label");

        // Grupo que garantiza una unica seccion seleccionada
        ToggleGroup group = new ToggleGroup();
        nav.getChildren().add(navTitle);
        addNavButton(nav, group, "Translation", SECTION_TRANSLATION);
        addNavButton(nav, group, "Local AI", SECTION_LOCAL_AI);
        addNavButton(nav, group, "Cloud services", SECTION_API_KEYS);
        addNavButton(nav, group, "Text recognition", SECTION_OCR);
        addNavButton(nav, group, "Security", SECTION_SECURITY);

        // Evitamos que el usuario deje la navegacion sin seleccion al pulsar el activo
        group.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null && oldToggle != null) {
                oldToggle.setSelected(true);
            }
        });
        return nav;
    }

    /**
     * Agrega un boton de navegacion lateral asociado a una seccion.
     * @param nav contenedor de navegacion
     * @param group grupo de toggles
     * @param label texto visible del boton
     * @param sectionId identificador de la seccion
     */
    private void addNavButton(VBox nav, ToggleGroup group, String label, String sectionId) {
        // Creamos el boton tipo toggle con estilo de item lateral
        ToggleButton button = new ToggleButton(label);
        button.getStyleClass().add("nav-item");
        button.setToggleGroup(group);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setUserData(sectionId);
        // Al pulsar mostramos la seccion correspondiente
        button.setOnAction(event -> showSection(sectionId, null));
        this.navButtons.put(sectionId, button);
        nav.getChildren().add(button);
    }

    /**
     * Muestra una seccion en el panel derecho y marca su boton en la navegacion.
     * @param sectionId identificador de la seccion
     */
    private void showSection(String sectionId, Map<String, VBox> sections) {
        // Reconstruimos el mapa bajo demanda cuando se invoca desde un boton
        Map<String, VBox> available = sections != null ? sections : builtSections;
        ToggleButton button = this.navButtons.get(sectionId);
        if (button != null && !button.isSelected()) {
            button.setSelected(true);
        }
        VBox content = available.get(sectionId);
        if (content == null) {
            content = available.get(SECTION_TRANSLATION);
        }
        // Cambiamos el contenido y volvemos al inicio del scroll
        this.sectionScroll.setContent(content);
        this.sectionScroll.setVvalue(0);
    }

    /**
     * Construye todas las secciones de ajustes y las guarda en el mapa interno.
     * @return mapa de secciones por identificador
     */
    private Map<String, VBox> buildSections() {
        // Cada seccion es un VBox con su titulo y tarjetas
        Map<String, VBox> sections = new LinkedHashMap<>();
        sections.put(SECTION_TRANSLATION, buildTranslationSection());
        sections.put(SECTION_LOCAL_AI, buildLocalAiSection());
        sections.put(SECTION_API_KEYS, buildApiKeysSection());
        sections.put(SECTION_OCR, buildOcrSection());
        sections.put(SECTION_SECURITY, buildSecuritySection());
        this.builtSections = sections;
        return sections;
    }

    /**
     * Construye la seccion de traduccion general (motor e idiomas).
     * @return VBox de la seccion
     */
    private VBox buildTranslationSection() {
        VBox section = createSection("Translation",
                "Choose how your pages are translated. Local AI is free and private; cloud services need an account.");

        // Motor de traduccion: local gratuito o servicios en la nube con clave API
        this.translationProviderCombo = new ComboBox<>();
        this.translationProviderCombo.setMaxWidth(Double.MAX_VALUE);
        this.translationProviderCombo.getItems().addAll(
                new Choice("ollama", "Local AI (free)"),
                new Choice("claude", "Claude (cloud)"),
                new Choice("gemini", "Gemini (cloud)"),
                new Choice("deepl", "DeepL (cloud)"),
                new Choice("google", "Google Cloud (cloud)"));
        selectChoice(this.translationProviderCombo, this.config.getTranslationProviderName());

        // Idioma origen por defecto
        this.sourceLanguageCombo = new ComboBox<>();
        this.sourceLanguageCombo.setMaxWidth(Double.MAX_VALUE);
        this.sourceLanguageCombo.getItems().addAll(
                new Choice("ja", "Japanese"),
                new Choice("ko", "Korean"));
        selectChoice(this.sourceLanguageCombo, this.config.getDefaultSourceLanguage());

        // Idioma destino por defecto
        this.targetLanguageCombo = new ComboBox<>();
        this.targetLanguageCombo.setMaxWidth(Double.MAX_VALUE);
        this.targetLanguageCombo.getItems().addAll(
                new Choice("es", "Spanish"),
                new Choice("en", "English"));
        selectChoice(this.targetLanguageCombo, this.config.getDefaultTargetLanguage());

        // Tarjeta de traduccion con filas etiqueta/control
        VBox engineCard = createCard("Translation service",
                "Pick the service that translates the dialogue. Cloud services use the keys you add in Cloud services.");
        engineCard.getChildren().addAll(
                formRow("Service", this.translationProviderCombo,
                        "Changes take effect as soon as you save."),
                formRow("From", this.sourceLanguageCombo, null),
                formRow("To", this.targetLanguageCombo, null));

        // Aviso de que el editor permite cambiar el par de idiomas por pagina
        Label note = hintLabel("You can still change the languages for a single page from the editor.");
        section.getChildren().addAll(engineCard, note);
        return section;
    }

    /**
     * Construye la seccion de IA local con modelos gratuitos recomendados.
     * @return VBox de la seccion
     */
    private VBox buildLocalAiSection() {
        VBox section = createSection("Local AI",
                "Translate privately on your computer for free. Choose a model and download it right here.");

        // Estado de la conexion con el motor local
        this.ollamaStatusLabel = new Label("Checking local AI...");
        this.ollamaStatusLabel.getStyleClass().add("muted");
        this.ollamaStatusLabel.setWrapText(true);

        // Lista de modelos recomendados para descargar con un clic
        this.recommendedModelCombo = new ComboBox<>();
        this.recommendedModelCombo.setMaxWidth(Double.MAX_VALUE);
        this.recommendedModelCombo.getItems().addAll(LocalModelCatalog.recommended());
        LocalModelInfo currentInfo = LocalModelCatalog.find(this.config.getOllamaModel());
        this.recommendedModelCombo.setValue(currentInfo != null ? currentInfo : LocalModelCatalog.recommended().get(0));

        // Descripcion del modelo recomendado seleccionado
        this.modelDescriptionLabel = hintLabel("");
        this.modelDescriptionLabel.setWrapText(true);

        // Modelo activo editable para permitir modelos personalizados
        this.activeModelCombo = new ComboBox<>();
        this.activeModelCombo.setEditable(true);
        this.activeModelCombo.setMaxWidth(Double.MAX_VALUE);
        Set<String> initialModels = new LinkedHashSet<>();
        for (LocalModelInfo info : LocalModelCatalog.recommended()) {
            initialModels.add(info.getId());
        }
        initialModels.add(this.config.getOllamaModel());
        this.activeModelCombo.getItems().addAll(initialModels);
        this.activeModelCombo.setValue(this.config.getOllamaModel());

        // Etiqueta con los modelos detectados en el equipo
        this.installedModelsLabel = hintLabel("Available models on this computer will appear here.");
        this.installedModelsLabel.setWrapText(true);

        // Al elegir un modelo recomendado actualizamos descripcion y modelo activo
        this.recommendedModelCombo.valueProperty().addListener((obs, old, info) -> {
            updateModelDescription(info);
            if (info != null) {
                ensureModelItem(info.getId());
                this.activeModelCombo.setValue(info.getId());
            }
        });
        updateModelDescription(this.recommendedModelCombo.getValue());

        // Progreso y estado de descarga del modelo
        this.pullProgress = new ProgressBar(0);
        this.pullProgress.setMaxWidth(Double.MAX_VALUE);
        this.pullProgress.setVisible(false);
        this.pullProgress.setManaged(false);
        this.pullStatusLabel = hintLabel("");
        this.pullStatusLabel.setWrapText(true);
        this.pullModelButton = new Button("Download model");
        this.pullModelButton.getStyleClass().add("button-primary");
        this.pullModelButton.setOnAction(event -> handlePullModel());

        VBox modelsCard = createCard("Models",
                "Pick a free model. If it is not on your computer yet, download it here with one click.");
        modelsCard.getChildren().addAll(
                formRow("Recommended", this.recommendedModelCombo, null),
                formRow("About", this.modelDescriptionLabel, null),
                formRow("Active model", this.activeModelCombo,
                        "Used when the translation service is Local AI."),
                formRow("Available", this.installedModelsLabel, null),
                formRow("Download", createPullActionBox(), null));

        // Ajustes tecnicos opcionales ocultos para no confundir al usuario
        this.ollamaUrlField = new TextField(this.config.getOllamaUrl());
        this.ollamaUrlField.setPromptText("http://127.0.0.1:11434");
        this.testOllamaButton = new Button("Test connection");
        this.testOllamaButton.getStyleClass().add("button-secondary");
        this.testOllamaButton.setOnAction(event -> handleTestOllama());
        HBox urlRow = new HBox(8, this.ollamaUrlField, this.testOllamaButton);
        HBox.setHgrow(this.ollamaUrlField, Priority.ALWAYS);
        VBox advancedContent = new VBox(10,
                formRow("Engine address", urlRow,
                        "Only change this if the local AI engine is running on another computer."));
        TitledPane advanced = new TitledPane("Advanced", advancedContent);
        advanced.setExpanded(false);
        advanced.getStyleClass().add("settings-advanced");

        VBox statusCard = createCard("Local AI status",
                "Local AI is optional. If it is not installed, you can still use the built-in tools or a cloud service.");
        statusCard.getChildren().addAll(
                formRow("Status", this.ollamaStatusLabel, null),
                advanced);

        Label offlineHint = hintLabel(
                "To use local AI, install Ollama from ollama.com once. MangaTL will detect it automatically.");
        section.getChildren().addAll(statusCard, modelsCard, offlineHint);
        return section;
    }

    /**
     * Crea el bloque de boton, barra de progreso y estado de descarga de modelos.
     * @return VBox con los controles de descarga
     */
    private VBox createPullActionBox() {
        // Fila con boton de descarga y barra de progreso
        HBox row = new HBox(10, this.pullModelButton, this.pullProgress);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(this.pullProgress, Priority.ALWAYS);
        return new VBox(6, row, this.pullStatusLabel);
    }

    /**
     * Actualiza la descripcion visible del modelo recomendado seleccionado.
     * @param info modelo seleccionado (puede ser null)
     */
    private void updateModelDescription(LocalModelInfo info) {
        if (info == null) {
            this.modelDescriptionLabel.setText("");
            return;
        }
        // Mostramos tamano, descripcion y si es la opcion recomendada
        this.modelDescriptionLabel.setText(info.getSizeLabel() + " download · " + info.getDescription());
    }

    /**
     * Construye la seccion de claves API para servicios en la nube.
     * @return VBox de la seccion
     */
    private VBox buildApiKeysSection() {
        VBox section = createSection("Cloud services",
                "Use a cloud service instead of local AI for translation, or add cloud text recognition. "
                        + "You only need a key for the service you choose.");

        // Checkbox para revelar u ocultar todos los secretos de la pantalla
        CheckBox showSecrets = new CheckBox("Show keys");
        showSecrets.getStyleClass().add("settings-check");
        showSecrets.selectedProperty().addListener((obs, old, selected) -> {
            for (SecretField field : this.revealableFields) {
                field.setRevealed(Boolean.TRUE.equals(selected));
            }
        });

        // Clave de Anthropic Claude (traduccion)
        this.anthropicKeyField = new SecretField(this.config.getAnthropicApiKey(), "Paste your Claude API key");
        this.anthropicKeyStatus = new Label();
        this.anthropicKeyStatus.getStyleClass().add("muted");
        bindSecretStatus(this.anthropicKeyField, this.anthropicKeyStatus);
        VBox anthropicBox = new VBox(6, this.anthropicKeyField,
                createKeyStatusRow("Claude", this.anthropicKeyStatus));

        // Clave de Google Gemini (traduccion)
        this.geminiKeyField = new SecretField(this.config.getGeminiApiKey(), "Paste your Gemini API key");
        this.geminiKeyStatus = new Label();
        this.geminiKeyStatus.getStyleClass().add("muted");
        bindSecretStatus(this.geminiKeyField, this.geminiKeyStatus);
        VBox geminiBox = new VBox(6, this.geminiKeyField,
                createKeyStatusRow("Gemini", this.geminiKeyStatus));

        // Clave de DeepL (traduccion)
        this.deepLKeyField = new SecretField(this.config.getDeepLApiKey(), "Paste your DeepL API key");
        this.deepLKeyStatus = new Label();
        this.deepLKeyStatus.getStyleClass().add("muted");
        bindSecretStatus(this.deepLKeyField, this.deepLKeyStatus);
        VBox deepLBox = new VBox(6, this.deepLKeyField, createKeyStatusRow("DeepL", this.deepLKeyStatus));

        // Clave de Google Cloud (traduccion y reconocimiento de texto)
        this.googleKeyField = new SecretField(this.config.getGoogleApiKey(), "Paste your Google Cloud API key");
        this.googleKeyStatus = new Label();
        this.googleKeyStatus.getStyleClass().add("muted");
        bindSecretStatus(this.googleKeyField, this.googleKeyStatus);
        VBox googleBox = new VBox(6, this.googleKeyField, createKeyStatusRow("Google Cloud", this.googleKeyStatus));

        VBox keysCard = createCard("Cloud translation",
                "These services can replace Local AI when translating dialogue. Add the key for the service you want to use.");
        keysCard.getChildren().addAll(
                showSecrets,
                formRow("Claude", anthropicBox,
                        "AI translation with Anthropic Claude. Use it instead of Local AI."),
                formRow("Gemini", geminiBox,
                        "AI translation with Google Gemini. Use it instead of Local AI."),
                formRow("DeepL", deepLBox,
                        "Fast translation specialized in languages. Use it instead of Local AI."),
                formRow("Google Cloud", googleBox,
                        "Translation by Google Cloud. The same key can also be used for Google text recognition."));

        VBox noteCard = createCard("What do I need?",
                "You do not need any key to use MangaTL. Local AI, the built-in reader and the editor work without keys. "
                        + "Add a key only if you prefer a cloud service. Keys are hidden on screen and stored privately on this computer.");
        section.getChildren().addAll(keysCard, noteCard);
        return section;
    }

    /**
     * Crea una fila pequena con el estado de una clave (configurada o no).
     * @param title etiqueta del servicio
     * @param statusLabel etiqueta de estado que se actualiza
     * @return HBox con la etiqueta y el estado
     */
    private HBox createKeyStatusRow(String title, Label statusLabel) {
        Label label = new Label(title + ":");
        label.getStyleClass().add("hint-label");
        HBox row = new HBox(6, label, statusLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /**
     * Conecta el estado visual de una clave con el contenido del campo.
     * @param field campo secreto
     * @param statusLabel etiqueta de estado a actualizar
     */
    private void bindSecretStatus(SecretField field, Label statusLabel) {
        // Actualizamos el estado cada vez que cambia el texto
        field.getText();
        field.maskedField.textProperty().addListener((obs, old, value) -> updateSecretStatus(statusLabel, value));
        updateSecretStatus(statusLabel, field.getText());
    }

    /**
     * Actualiza el texto y color de estado de una clave API.
     * @param statusLabel etiqueta a actualizar
     * @param value valor actual del campo
     */
    private void updateSecretStatus(Label statusLabel, String value) {
        boolean configured = value != null && !value.trim().isEmpty();
        statusLabel.setText(configured ? "Configured" : "Not set");
        statusLabel.getStyleClass().removeAll("status-online", "status-offline", "muted");
        statusLabel.getStyleClass().add(configured ? "status-online" : "muted");
    }

    /**
     * Construye la seccion de reconocimiento de texto.
     * @return VBox de la seccion
     */
    private VBox buildOcrSection() {
        VBox section = createSection("Text recognition",
                "Choose how Japanese and Korean dialogue is read from your pages.");

        // Motor de lectura: integrado local o servicios en la nube
        this.ocrProviderCombo = new ComboBox<>();
        this.ocrProviderCombo.setMaxWidth(Double.MAX_VALUE);
        this.ocrProviderCombo.getItems().addAll(
                new Choice("flask", "Built-in local reader (free)"),
                new Choice("google", "Google Cloud Vision (cloud)"),
                new Choice("azure", "Azure AI Vision (cloud)"));
        selectChoice(this.ocrProviderCombo, this.config.getOcrProviderName());

        // Direccion y clave de Azure Vision
        this.azureEndpointField = new TextField(this.config.getAzureVisionEndpoint());
        this.azureEndpointField.setPromptText("https://your-resource.cognitiveservices.azure.com");
        this.azureKeyField = new SecretField(this.config.getAzureApiKey(), "Paste your Azure Vision key");
        this.azureKeyStatus = new Label();
        this.azureKeyStatus.getStyleClass().add("muted");
        bindSecretStatus(this.azureKeyField, this.azureKeyStatus);
        VBox azureKeyBox = new VBox(6, this.azureKeyField,
                createKeyStatusRow("Azure Vision", this.azureKeyStatus));

        // Estado y prueba del lector local integrado
        this.flaskStatusLabel = new Label("Checking local reader...");
        this.flaskStatusLabel.getStyleClass().add("muted");
        this.flaskStatusLabel.setWrapText(true);
        this.testFlaskButton = new Button("Test local reader");
        this.testFlaskButton.getStyleClass().add("button-secondary");
        this.testFlaskButton.setOnAction(event -> handleTestFlask());

        VBox engineCard = createCard("Reader",
                "The built-in reader is free and works automatically. Cloud readers are optional.");
        engineCard.getChildren().addAll(
                formRow("Reader", this.ocrProviderCombo,
                        "Google Cloud Vision uses the Google Cloud key from Cloud services."));

        // Los campos de Azure solo se habilitan cuando se elige ese proveedor
        javafx.beans.binding.BooleanBinding azureDisabled = javafx.beans.binding.Bindings.createBooleanBinding(() -> {
            Choice selected = this.ocrProviderCombo.getValue();
            return selected == null || !"azure".equals(selected.code);
        }, this.ocrProviderCombo.valueProperty());
        this.azureEndpointField.disableProperty().bind(azureDisabled);
        this.azureKeyField.disableProperty().bind(azureDisabled);
        engineCard.getChildren().addAll(
                formRow("Azure address", this.azureEndpointField,
                        "Only needed for Azure AI Vision."),
                formRow("Azure key", azureKeyBox, null));

        VBox localCard = createCard("Built-in reader",
                "Reads dialogue locally on this computer. It starts automatically with MangaTL.");
        HBox flaskAction = new HBox(10, this.testFlaskButton);
        flaskAction.setAlignment(Pos.CENTER_LEFT);
        localCard.getChildren().addAll(
                formRow("Status", this.flaskStatusLabel, null),
                formRow("", flaskAction, null));

        section.getChildren().addAll(engineCard, localCard);
        return section;
    }

    /**
     * Construye la seccion de seguridad (contrasena y privacidad).
     * @return VBox de la seccion
     */
    private VBox buildSecuritySection() {
        VBox section = createSection("Security",
                "Protect access to MangaTL and keep your information private.");

        // Estado actual de la contrasena
        this.passwordStateLabel = new Label();
        this.passwordStateLabel.setWrapText(true);
        updatePasswordStateLabel();

        // Campos para cambiar la contrasena
        this.currentPasswordField = new PasswordField();
        this.currentPasswordField.setPromptText("Current password");
        this.newPasswordField = new PasswordField();
        this.newPasswordField.setPromptText("New password (at least 8 characters)");
        this.confirmPasswordField = new PasswordField();
        this.confirmPasswordField.setPromptText("Confirm new password");

        // Boton de actualizacion y mensaje de resultado
        Button updatePasswordButton = new Button("Update password");
        updatePasswordButton.getStyleClass().add("button-secondary");
        updatePasswordButton.setOnAction(event -> handleUpdatePassword());
        this.passwordFormStatus = hintLabel("");
        this.passwordFormStatus.setWrapText(true);

        VBox passwordCard = createCard("App password",
                "Use this password to open MangaTL on this computer. You can change it at any time.");
        passwordCard.getChildren().addAll(
                formRow("Status", this.passwordStateLabel, null),
                formRow("Current password", this.currentPasswordField, null),
                formRow("New password", this.newPasswordField, "Use at least " + PasswordHasher.MIN_PASSWORD_LENGTH + " characters."),
                formRow("Confirm password", this.confirmPasswordField, null),
                formRow("", new VBox(8, updatePasswordButton, this.passwordFormStatus), null));

        // Resumen de privacidad en lenguaje claro
        VBox storageCard = createCard("Privacy",
                "Your settings and keys stay on this computer.");
        storageCard.getChildren().addAll(
                infoRow("Settings", "Saved privately for your user account"),
                infoRow("API keys", "Hidden on screen and never shared"),
                infoRow("Password", "Stored securely, never as plain text"),
                infoRow("Local tools", "Text recognition and cleanup run on this computer"));

        section.getChildren().addAll(passwordCard, storageCard);
        return section;
    }

    /**
     * Actualiza la etiqueta que indica si hay contrasena personalizada.
     */
    private void updatePasswordStateLabel() {
        boolean custom = this.config.hasCustomPassword();
        this.passwordStateLabel.setText(custom
                ? "Your own password is set."
                : "Using the default password. Set your own password below.");
        this.passwordStateLabel.getStyleClass().removeAll("status-online", "status-offline", "muted");
        this.passwordStateLabel.getStyleClass().add(custom ? "status-online" : "status-offline");
    }

    /**
     * Crea el contenedor base de una seccion con titulo y subtitulo.
     * @param title titulo de la seccion
     * @param subtitle descripcion breve
     * @return VBox con la estructura base
     */
    private VBox createSection(String title, String subtitle) {
        // Contenedor vertical con padding consistente
        VBox section = new VBox(14);
        section.getStyleClass().add("settings-pane");
        section.setPadding(new Insets(22, 24, 26, 24));

        // Cabecera de la seccion
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("section-title");
        Label subtitleLabel = new Label(subtitle);
        subtitleLabel.getStyleClass().add("muted");
        subtitleLabel.setWrapText(true);
        section.getChildren().addAll(titleLabel, subtitleLabel);
        return section;
    }

    /**
     * Crea una tarjeta de ajustes con titulo y descripcion.
     * @param title titulo de la tarjeta
     * @param description texto descriptivo
     * @return VBox estilizada como tarjeta
     */
    private VBox createCard(String title, String description) {
        // Titulo y descripcion de la tarjeta
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("settings-card-title");
        Label descriptionLabel = new Label(description);
        descriptionLabel.getStyleClass().add("hint-label");
        descriptionLabel.setWrapText(true);
        VBox card = new VBox(12, titleLabel, descriptionLabel);
        card.getStyleClass().add("settings-card");
        card.setMaxWidth(860);
        return card;
    }

    /**
     * Crea una fila de formulario con etiqueta a la izquierda y control a la derecha.
     * @param label texto de la etiqueta
     * @param control control o contenedor del control
     * @param hint texto de ayuda opcional debajo del control
     * @return HBox con la fila formateada
     */
    private HBox formRow(String label, Node control, String hint) {
        // Etiqueta de ancho fijo para alinear los controles en columna
        Label keyLabel = new Label(label);
        keyLabel.getStyleClass().add("form-label");
        keyLabel.setMinWidth(150);
        keyLabel.setPrefWidth(150);
        keyLabel.setWrapText(true);

        // Contenedor del control y su pista
        VBox controlBox = new VBox(5, control);
        HBox.setHgrow(controlBox, Priority.ALWAYS);
        controlBox.setMaxWidth(Double.MAX_VALUE);
        if (control instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        if (hint != null && !hint.isEmpty()) {
            Label hintLabel = hintLabel(hint);
            hintLabel.setWrapText(true);
            controlBox.getChildren().add(hintLabel);
        }
        HBox row = new HBox(16, keyLabel, controlBox);
        row.setAlignment(Pos.TOP_LEFT);
        row.setMaxWidth(Double.MAX_VALUE);
        return row;
    }

    /**
     * Crea una fila clave/valor para mostrar informacion de solo lectura.
     * @param key nombre del dato
     * @param value valor visible
     * @return HBox con la fila
     */
    private HBox infoRow(String key, String value) {
        // Etiqueta de clave y valor con ajuste de linea
        Label keyLabel = new Label(key);
        keyLabel.getStyleClass().add("form-label");
        keyLabel.setMinWidth(150);
        keyLabel.setPrefWidth(150);
        keyLabel.setWrapText(true);
        Label valueLabel = new Label(value);
        valueLabel.getStyleClass().add("info-value");
        valueLabel.setWrapText(true);
        valueLabel.setMinWidth(0);
        HBox.setHgrow(valueLabel, Priority.ALWAYS);
        HBox row = new HBox(16, keyLabel, valueLabel);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    /**
     * Crea una etiqueta de ayuda con estilo secundario.
     * @param text texto de la etiqueta
     * @return Label estilizada
     */
    private Label hintLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("hint-label");
        label.setWrapText(true);
        return label;
    }

    /**
     * Selecciona una opcion de un ComboBox por su codigo interno.
     * @param combo desplegable de opciones
     * @param code codigo a seleccionar
     */
    private void selectChoice(ComboBox<Choice> combo, String code) {
        String normalized = code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
        // Buscamos la opcion que coincide con el codigo; si no existe usamos la primera
        for (Choice choice : combo.getItems()) {
            if (choice.code.equals(normalized)) {
                combo.setValue(choice);
                return;
            }
        }
        combo.setValue(combo.getItems().get(0));
    }

    /**
     * Obtiene el codigo interno de la opcion seleccionada.
     * @param combo desplegable de opciones
     * @return codigo seleccionado o cadena vacia
     */
    private String choiceCode(ComboBox<Choice> combo) {
        Choice value = combo.getValue();
        return value == null ? "" : value.code;
    }

    /**
     * Asegura que un modelo aparezca en la lista de modelos activos.
     * @param modelId identificador del modelo
     */
    private void ensureModelItem(String modelId) {
        if (modelId == null || modelId.trim().isEmpty()) {
            return;
        }
        String clean = modelId.trim();
        if (!this.activeModelCombo.getItems().contains(clean)) {
            this.activeModelCombo.getItems().add(clean);
        }
    }

    /**
     * Obtiene el modelo activo escrito o seleccionado en el ComboBox editable.
     * @return identificador del modelo activo
     */
    private String selectedModel() {
        // En un ComboBox editable el texto puede no haberse confirmado como value
        String editorText = this.activeModelCombo.getEditor().getText();
        if (editorText != null && !editorText.trim().isEmpty()) {
            return editorText.trim();
        }
        String value = this.activeModelCombo.getValue();
        return value == null ? "" : value.trim();
    }

    /**
     * Guarda y aplica toda la configuracion introducida por el usuario.
     */
    private void handleSave() {
        // Validamos primero las URLs configurables
        String ollamaUrl = AppConfig.stripTrailingSlash(this.ollamaUrlField.getText() == null
                ? "" : this.ollamaUrlField.getText().trim());
        if (!AppConfig.isValidHttpUrl(ollamaUrl)) {
            showSaveError("The local AI address is not valid. Reset it under Advanced or choose a cloud service.",
                    SECTION_LOCAL_AI);
            return;
        }
        String model = selectedModel();
        if (model.isEmpty()) {
            showSaveError("Choose a local AI model first.", SECTION_LOCAL_AI);
            return;
        }

        // Leemos los secretos sin recortar su contenido interno pero si los extremos
        String deepLKey = this.deepLKeyField.getText() == null ? "" : this.deepLKeyField.getText().trim();
        String googleKey = this.googleKeyField.getText() == null ? "" : this.googleKeyField.getText().trim();
        String anthropicKey = this.anthropicKeyField.getText() == null ? "" : this.anthropicKeyField.getText().trim();
        String geminiKey = this.geminiKeyField.getText() == null ? "" : this.geminiKeyField.getText().trim();
        String azureEndpoint = this.azureEndpointField.getText() == null ? "" : this.azureEndpointField.getText().trim();
        String azureKey = this.azureKeyField.getText() == null ? "" : this.azureKeyField.getText().trim();
        String translationProvider = choiceCode(this.translationProviderCombo);
        String ocrProvider = choiceCode(this.ocrProviderCombo);

        // Validamos que los motores elegidos tengan sus credenciales
        if ("deepl".equals(translationProvider) && deepLKey.isEmpty()) {
            showSaveError("Add your DeepL key to use DeepL, or choose another translation service.", SECTION_API_KEYS);
            return;
        }
        if (("google".equals(translationProvider) || "google".equals(ocrProvider)) && googleKey.isEmpty()) {
            showSaveError("Add your Google Cloud key to use Google, or choose another service.", SECTION_API_KEYS);
            return;
        }
        if ("claude".equals(translationProvider) && anthropicKey.isEmpty()) {
            showSaveError("Add your Claude key to use Claude, or choose another translation service.", SECTION_API_KEYS);
            return;
        }
        if ("gemini".equals(translationProvider) && geminiKey.isEmpty()) {
            showSaveError("Add your Gemini key to use Gemini, or choose another translation service.", SECTION_API_KEYS);
            return;
        }
        if ("azure".equals(ocrProvider)) {
            if (!AppConfig.isValidHttpUrl(azureEndpoint)) {
                showSaveError("Add a valid Azure address to use Azure text recognition.", SECTION_OCR);
                return;
            }
            if (azureKey.isEmpty()) {
                showSaveError("Add your Azure key to use Azure text recognition.", SECTION_OCR);
                return;
            }
        }

        // Aplicamos los valores a la configuracion en memoria
        this.config.set("translation.provider", translationProvider);
        this.config.set("language.source", choiceCode(this.sourceLanguageCombo));
        this.config.set("language.target", choiceCode(this.targetLanguageCombo));
        this.config.set("ollama.url", ollamaUrl);
        this.config.set("ollama.model", model);
        this.config.set("deepl.api.key", deepLKey);
        this.config.set("google.api.key", googleKey);
        this.config.set("anthropic.api.key", anthropicKey);
        this.config.set("gemini.api.key", geminiKey);
        this.config.set("ocr.provider", ocrProvider);
        this.config.set("azure.vision.endpoint", AppConfig.stripTrailingSlash(azureEndpoint));
        this.config.set("azure.api.key", azureKey);

        try {
            // Persistimos de forma atomica con permisos restringidos
            this.config.save();
        } catch (IOException e) {
            logger.error("No se pudo guardar la configuracion: {}", e.getMessage(), e);
            setSettingsStatus("We couldn't save your settings. Please try again.", false);
            return;
        }

        // Recargamos los proveedores para aplicar el cambio sin reiniciar
        if (this.screenController != null) {
            this.screenController.notifyConfigChanged();
        }
        // Actualizamos el estado visual de las claves
        updateSecretStatus(this.deepLKeyStatus, deepLKey);
        updateSecretStatus(this.googleKeyStatus, googleKey);
        updateSecretStatus(this.anthropicKeyStatus, anthropicKey);
        updateSecretStatus(this.geminiKeyStatus, geminiKey);
        updateSecretStatus(this.azureKeyStatus, azureKey);
        setSettingsStatus("Settings saved and applied.", true);
        logger.info("Configuracion actualizada desde Ajustes (traduccion={}, ocr={}, modelo={})",
                translationProvider, ocrProvider, model);
    }

    /**
     * Muestra un error de guardado y navega a la seccion que lo provoco.
     * @param message mensaje de error
     * @param section seccion a mostrar
     */
    private void showSaveError(String message, String section) {
        setSettingsStatus(message, false);
        showSection(section, this.builtSections);
    }

    /**
     * Actualiza la barra de estado inferior.
     * @param message texto visible
     * @param success true para estilo correcto, false para error
     */
    private void setSettingsStatus(String message, boolean success) {
        this.settingsStatusLabel.setText(message);
        this.settingsStatusLabel.getStyleClass().removeAll("status-online", "status-offline");
        this.settingsStatusLabel.getStyleClass().add(success ? "status-online" : "status-offline");
    }

    /**
     * Prueba la conexion con Ollama en segundo plano y lista los modelos instalados.
     */
    private void handleTestOllama() {
        // Validamos la URL antes de lanzar la peticion
        String url = AppConfig.stripTrailingSlash(this.ollamaUrlField.getText() == null
                ? "" : this.ollamaUrlField.getText().trim());
        if (!AppConfig.isValidHttpUrl(url)) {
            setOllamaStatus("The local AI address is not valid.", false);
            return;
        }
        // Bloqueamos el boton mientras se consulta el servidor
        this.testOllamaButton.setDisable(true);
        setOllamaStatus("Checking local AI...", true);
        OllamaModelService service = new OllamaModelService(url, Duration.ofSeconds(5));
        Task<List<String>> task = new Task<>() {
            @Override
            protected List<String> call() throws Exception {
                // La llamada HTTP se ejecuta fuera del hilo de JavaFX
                return service.listInstalledModels();
            }
        };
        task.setOnSucceeded(event -> {
            this.testOllamaButton.setDisable(false);
            List<String> installed = task.getValue();
            applyInstalledModels(installed);
            setOllamaStatus("Local AI is ready · " + installed.size() + " model(s) available", true);
        });
        task.setOnFailed(event -> {
            this.testOllamaButton.setDisable(false);
            setOllamaStatus("Local AI is not available. Install Ollama to use it.", false);
        });
        startDaemon(task, "ollama-test");
    }

    /**
     * Actualiza las listas de modelos con los modelos instalados detectados.
     * @param installed modelos instalados en el servidor Ollama
     */
    private void applyInstalledModels(List<String> installed) {
        // Guardamos la ultima lista detectada para refrescar tras una descarga
        List<String> cleanInstalled = installed == null ? new ArrayList<>() : new ArrayList<>(installed);
        this.lastInstalledModels = new ArrayList<>(cleanInstalled);
        // Mantenemos los recomendados y agregamos los instalados adicionales
        Set<String> merged = new LinkedHashSet<>();
        for (LocalModelInfo info : LocalModelCatalog.recommended()) {
            merged.add(info.getId());
        }
        merged.addAll(cleanInstalled);
        String current = selectedModel();
        this.activeModelCombo.getItems().setAll(merged);
        if (!current.isEmpty()) {
            this.activeModelCombo.setValue(current);
        }
        // Mostramos la lista de instalados en la interfaz
        if (cleanInstalled.isEmpty()) {
            this.installedModelsLabel.setText("No models yet. Choose a model and click Download model.");
        } else {
            this.installedModelsLabel.setText(String.join(", ", cleanInstalled));
        }
    }

    /**
     * Descarga el modelo activo mediante Ollama y muestra el progreso en la interfaz.
     */
    private void handlePullModel() {
        final String model = selectedModel();
        if (model.isEmpty()) {
            this.pullStatusLabel.setText("Choose or type a model first.");
            return;
        }
        final String url = AppConfig.stripTrailingSlash(this.ollamaUrlField.getText() == null
                ? "" : this.ollamaUrlField.getText().trim());
        if (!AppConfig.isValidHttpUrl(url)) {
            this.pullStatusLabel.setText("The local AI address is not valid.");
            return;
        }
        // Preparamos los indicadores visuales de progreso
        this.pullModelButton.setDisable(true);
        this.pullProgress.setVisible(true);
        this.pullProgress.setManaged(true);
        this.pullProgress.setProgress(-1);
        this.pullStatusLabel.setText("Starting download...");
        OllamaModelService service = new OllamaModelService(url, Duration.ofSeconds(5));
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                // La descarga es streaming y reporta avance mediante el listener
                service.pullModel(model, (status, completed, total) -> {
                    if (total > 0) {
                        double fraction = (double) completed / (double) total;
                        updateProgress(completed, total);
                        updateMessage(String.format(Locale.ROOT, "%s — %d%% (%.1f / %.1f GB)",
                                friendlyDownloadStatus(status), (int) Math.min(100, Math.round(fraction * 100)),
                                completed / 1_000_000_000.0, total / 1_000_000_000.0));
                    } else {
                        updateProgress(-1, 1);
                        updateMessage(friendlyDownloadStatus(status));
                    }
                });
                return null;
            }
        };
        task.progressProperty().addListener((obs, old, value) -> this.pullProgress.setProgress(value.doubleValue()));
        task.messageProperty().addListener((obs, old, value) -> this.pullStatusLabel.setText(value));
        task.setOnSucceeded(event -> {
            this.pullModelButton.setDisable(false);
            this.pullProgress.setProgress(1);
            this.pullStatusLabel.setText("Model " + model + " is ready to use.");
            // El modelo descargado pasa a formar parte de los instalados
            List<String> installed = new ArrayList<>(this.lastInstalledModels);
            if (!installed.contains(model)) {
                installed.add(model);
            }
            applyInstalledModels(installed);
            ensureModelItem(model);
            this.activeModelCombo.setValue(model);
            setOllamaStatus("Local AI is ready · model " + model + " available", true);
        });
        task.setOnFailed(event -> {
            this.pullModelButton.setDisable(false);
            this.pullProgress.setProgress(0);
            this.pullStatusLabel.setText("We couldn't download this model. Check your connection and try again.");
        });
        startDaemon(task, "ollama-pull");
    }

    /**
     * Convierte los estados tecnicos de descarga en mensajes claros para el usuario.
     * @param status estado informado por el motor local
     * @return texto amigable
     */
    private static String friendlyDownloadStatus(String status) {
        String value = status == null ? "" : status.toLowerCase(Locale.ROOT);
        if (value.contains("manifest")) {
            return "Preparing download";
        }
        if (value.contains("download")) {
            return "Downloading";
        }
        if (value.contains("verif")) {
            return "Checking files";
        }
        if (value.contains("writ") || value.contains("install")) {
            return "Installing";
        }
        if (value.contains("success")) {
            return "Finishing";
        }
        return "Downloading";
    }

    /**
     * Prueba la conexion con el microservidor Flask local en segundo plano.
     */
    private void handleTestFlask() {
        if (this.flaskClient == null) {
            setFlaskStatus("The local reader is not available right now.", false);
            return;
        }
        this.testFlaskButton.setDisable(true);
        setFlaskStatus("Checking local reader...", true);
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                // checkHealth hace la peticion HTTP fuera del hilo de UI
                return SettingsScreen.this.flaskClient.checkHealth();
            }
        };
        task.setOnSucceeded(event -> {
            this.testFlaskButton.setDisable(false);
            if (Boolean.TRUE.equals(task.getValue())) {
                setFlaskStatus("Local reader is ready.", true);
            } else {
                setFlaskStatus("Local reader is not available.", false);
            }
        });
        task.setOnFailed(event -> {
            this.testFlaskButton.setDisable(false);
            setFlaskStatus("Local reader is not available.", false);
        });
        startDaemon(task, "flask-test");
    }

    /**
     * Actualiza el estado de la conexion con Ollama.
     * @param text mensaje visible
     * @param ok true para conexion correcta
     */
    private void setOllamaStatus(String text, boolean ok) {
        this.ollamaStatusLabel.setText(text);
        this.ollamaStatusLabel.getStyleClass().removeAll("status-online", "status-offline", "muted");
        this.ollamaStatusLabel.getStyleClass().add(ok ? "status-online" : "status-offline");
    }

    /**
     * Actualiza el estado de la conexion con Flask.
     * @param text mensaje visible
     * @param ok true para conexion correcta
     */
    private void setFlaskStatus(String text, boolean ok) {
        this.flaskStatusLabel.setText(text);
        this.flaskStatusLabel.getStyleClass().removeAll("status-online", "status-offline", "muted");
        this.flaskStatusLabel.getStyleClass().add(ok ? "status-online" : "status-offline");
    }

    /**
     * Cambia la contrasena local validando los campos del formulario.
     */
    private void handleUpdatePassword() {
        if (this.authService == null) {
            setPasswordFormStatus("The app password cannot be changed right now.", false);
            return;
        }
        String current = this.currentPasswordField.getText();
        String next = this.newPasswordField.getText();
        String confirm = this.confirmPasswordField.getText();
        // Validamos que la contrasena actual sea correcta
        if (current == null || current.isEmpty() || !this.authService.verifyCurrentPassword(current)) {
            setPasswordFormStatus("Current password is incorrect.", false);
            return;
        }
        // Aplicamos la politica minima de longitud
        if (!PasswordHasher.meetsPolicy(next)) {
            setPasswordFormStatus("New password must be at least " + PasswordHasher.MIN_PASSWORD_LENGTH + " characters.", false);
            return;
        }
        // Confirmamos que ambas entradas coinciden
        if (!next.equals(confirm)) {
            setPasswordFormStatus("New passwords do not match.", false);
            return;
        }
        // Persistimos el nuevo hash PBKDF2
        if (!this.authService.updatePassword(next)) {
            setPasswordFormStatus("Could not save the new password.", false);
            return;
        }
        // Limpiamos los campos sensibles y actualizamos el estado
        this.currentPasswordField.clear();
        this.newPasswordField.clear();
        this.confirmPasswordField.clear();
        updatePasswordStateLabel();
        setPasswordFormStatus("Password updated. Use it the next time you sign in.", true);
    }

    /**
     * Actualiza el mensaje de estado del formulario de contrasena.
     * @param message texto visible
     * @param ok true si la operacion fue correcta
     */
    private void setPasswordFormStatus(String message, boolean ok) {
        this.passwordFormStatus.setText(message);
        this.passwordFormStatus.getStyleClass().removeAll("status-online", "status-offline", "hint-label");
        this.passwordFormStatus.getStyleClass().add(ok ? "status-online" : "status-offline");
    }

    /**
     * Consulta en segundo plano el estado de Ollama al abrir la pantalla.
     */
    private void refreshLocalServicesAsync() {
        // Solo lanzamos la comprobacion si la seccion local sigue disponible
        if (this.ollamaUrlField == null) {
            return;
        }
        String url = AppConfig.stripTrailingSlash(this.config.getOllamaUrl());
        if (!AppConfig.isValidHttpUrl(url)) {
            return;
        }
        OllamaModelService service = new OllamaModelService(url, Duration.ofSeconds(3));
        Task<List<String>> task = new Task<>() {
            @Override
            protected List<String> call() throws Exception {
                return service.listInstalledModels();
            }
        };
        task.setOnSucceeded(event -> {
            List<String> installed = task.getValue();
            applyInstalledModels(installed);
            setOllamaStatus("Local AI is ready · " + installed.size() + " model(s) available", true);
        });
        task.setOnFailed(event -> setOllamaStatus(
                "Local AI is not installed. You can still use the built-in tools or a cloud service.", false));
        startDaemon(task, "ollama-refresh");
    }

    /**
     * Ejecuta una tarea JavaFX en un hilo daemon para no bloquear la interfaz.
     * @param task tarea a ejecutar
     * @param name nombre del hilo
     */
    private void startDaemon(Task<?> task, String name) {
        // Hilos daemon para que no impidan cerrar la aplicacion
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }
}
