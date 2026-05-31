package com.mangatl.ui.screens;

// Imports necesarios para construir la UI del editor y manejar archivos e imágenes.

import com.mangatl.controllers.ScreenController;
import com.mangatl.controllers.TranslationController;
import com.mangatl.models.Bubble;
import com.mangatl.services.FlaskClient;
import com.mangatl.ui.components.ImageEditorPane;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;

/**
 * EditorScreen es la pantalla principal de edición donde el usuario carga una imagen,
 * ejecuta el pipeline de OCR+traducción y revisa/edita los globos detectados.
 */
public class EditorScreen extends BorderPane {

    // Controlador de pantallas para navegar entre vistas.
    private final ScreenController screenController;
    // Controlador que ejecuta el flujo de OCR y traducción.
    private final TranslationController translationController;
    // Cliente Flask para interacciones con el microservicio (si es necesario).
    private final FlaskClient flaskClient;

    // Archivo seleccionado por el usuario para procesar.
    private File selectedFile;
    // Contenedor central donde se mostrará el ImageEditorPane con los overlays.
    private final StackPane editorContainer;
    // Label en la parte inferior para mostrar estado y mensajes al usuario.
    private final Label statusLabel;

    /**
     * Constructor de EditorScreen.
     * @param screenController controlador de pantallas para la navegación
     * @param translationController controlador que orquesta OCR y traducción
     * @param flaskClient cliente para comunicarse con el microservidor Flask
     */
    public EditorScreen(ScreenController screenController, TranslationController translationController, FlaskClient flaskClient) {
        // Guardamos las dependencias inyectadas para usarlas en los handlers.
        this.screenController = screenController;
        this.translationController = translationController;
        this.flaskClient = flaskClient;

        // Barra superior con controles: Back, título, combos de idioma, Load y Process.
        HBox topBar = new HBox(8);
        topBar.setPadding(new Insets(8));
        topBar.setAlignment(Pos.CENTER_LEFT);

        // Botón Back que vuelve a la pantalla principal.
        Button backButton = new Button("Back");
        backButton.setOnAction(evt -> this.screenController.showMainScreen());

        // Título de la pantalla.
        Label titleLabel = new Label("Editor");
        titleLabel.setPadding(new Insets(0, 8, 0, 8));

        // ComboBox para idioma origen con opciones Japanese y Korean.
        ComboBox<String> sourceCombo = new ComboBox<>();
        sourceCombo.getItems().addAll("Japanese", "Korean");
        sourceCombo.setValue("Japanese");

        // ComboBox para idioma destino con opciones Spanish y English.
        ComboBox<String> targetCombo = new ComboBox<>();
        targetCombo.getItems().addAll("Spanish", "English");
        targetCombo.setValue("Spanish");

        // Botón Load Image para seleccionar un archivo local.
        Button loadButton = new Button("Load Image");
        // Label de estado inicial (vacío).
        statusLabel = new Label("");

        // Botón Process para ejecutar OCR + traducción sobre la imagen seleccionada.
        Button processButton = new Button("Process");

        // Añadimos los controles a la barra superior en el orden requerido.
        topBar.getChildren().addAll(backButton, titleLabel, sourceCombo, targetCombo, loadButton, processButton);

        // Contenedor central donde se mostrará el ImageEditorPane resultante.
        editorContainer = new StackPane();
        // No fijamos un tamaño prefijado: permitimos que el contenedor se expanda
        // y llene el centro del BorderPane. Usamos setMaxSize para permitir expansión.
        editorContainer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        // Configuramos el comportamiento del botón Load Image.
        loadButton.setOnAction(evt -> {
            // Abrimos un FileChooser restringido a imágenes comunes.
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select image");
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Image Files", "*.jpg", "*.jpeg", "*.png", "*.webp")
            );
            File file = chooser.showOpenDialog(this.getScene() != null ? this.getScene().getWindow() : null);
            if (file != null) {
                // Guardamos el archivo seleccionado y actualizamos el estado.
                this.selectedFile = file;
                statusLabel.setText("Selected: " + file.getName());
            }
        });

        // Configuramos el comportamiento del botón Process.
        processButton.setOnAction(evt -> {
            // Verificamos que el usuario seleccionó un archivo previamente.
            if (this.selectedFile == null) {
                statusLabel.setText("No image selected");
                return;
            }

            try {
                // Leemos el archivo y lo codificamos en Base64.
                byte[] bytes = Files.readAllBytes(this.selectedFile.toPath());
                String imageBase64 = Base64.getEncoder().encodeToString(bytes);

                // Determinamos los códigos de idioma según la selección del usuario.
                String source = "ja"; // Japanese por defecto
                if ("Korean".equals(sourceCombo.getValue())) {
                    source = "ko";
                }
                String target = "es"; // Spanish por defecto
                if ("English".equals(targetCombo.getValue())) {
                    target = "en";
                }

                // Ejecutamos el pipeline de OCR + traducción y obtenemos los globos.
                List<Bubble> bubbles = this.translationController.processPage(imageBase64, source, target);

                // Creamos la imagen para mostrar en el ImageEditorPane.
                Image image = new Image(this.selectedFile.toURI().toString());

                // Creamos el ImageEditorPane con el callback que actualiza el estado cuando se edita un Bubble.
                ImageEditorPane editorPane = new ImageEditorPane(image, bubbles, (Consumer<Bubble>) bubble -> {
                    // Actualizamos el label de estado indicando que un globo fue editado.
                    statusLabel.setText("Edited bubble: " + (bubble.getId() != null ? bubble.getId() : "(no id)"));
                });

                // Antes de agregar el editorPane al contenedor enlazamos su tamaño
                // al tamaño del contenedor para que la imagen escale correctamente.
                editorPane.bindSize(editorContainer);
                // Colocamos el editorPane en el contenedor central, reemplazando lo anterior.
                editorContainer.getChildren().clear();
                editorContainer.getChildren().add(editorPane);

                // Actualizamos el estado con el número de globos detectados.
                statusLabel.setText("Detected bubbles: " + (bubbles != null ? bubbles.size() : 0));
            } catch (Exception e) {
                // En caso de error actualizamos el estado con el mensaje.
                statusLabel.setText("Error processing image: " + e.getMessage());
            }
        });

        // Asignamos las regiones del BorderPane: top, center y bottom según la especificación.
        this.setTop(topBar);
        this.setCenter(editorContainer);
        this.setBottom(statusLabel);
        BorderPane.setAlignment(statusLabel, Pos.CENTER);
    }
}
