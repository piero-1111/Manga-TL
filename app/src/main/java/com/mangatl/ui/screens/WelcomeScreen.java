package com.mangatl.ui.screens;

import com.mangatl.controllers.ScreenController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * WelcomeScreen representa la ventana de inicio de la aplicacion de escritorio.
 * Presenta una barra superior, un panel de acciones rapidas para abrir el
 * editor o iniciar sesion y un panel informativo con las capacidades locales.
 */
public class WelcomeScreen extends VBox {

    // Referencia al controlador de pantallas para navegar hacia otras vistas
    private final ScreenController screenController;

    /**
     * Construye la pantalla de bienvenida con su barra superior y paneles.
     * El contenido se coloca dentro de un ScrollPane para que nunca se recorte
     * en ventanas pequenas.
     * @param screenController el controlador que gestiona la navegacion entre pantallas
     */
    public WelcomeScreen(ScreenController screenController) {
        // Guardamos la referencia del controlador para usarla en los botones
        this.screenController = screenController;
        // Fondo general de la ventana de inicio
        this.getStyleClass().add("welcome-root");

        // Barra superior con la marca y una nota de aplicacion de escritorio
        HBox topBar = new HBox(10);
        topBar.getStyleClass().add("top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);
        Label markLabel = new Label("MT");
        markLabel.getStyleClass().add("brand-mark");
        Label brandLabel = new Label("MangaTL");
        brandLabel.getStyleClass().add("brand-title");
        Label studioLabel = new Label("Translation Studio");
        studioLabel.getStyleClass().add("muted");
        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        Label localLabel = new Label("Local-first desktop app");
        localLabel.getStyleClass().add("hint-label");
        topBar.getChildren().addAll(markLabel, brandLabel, studioLabel, topSpacer, localLabel);

        // Panel izquierdo con acciones de inicio
        Label eyebrowLabel = new Label("START");
        eyebrowLabel.getStyleClass().add("field-label");
        Label titleLabel = new Label("Translate manga & manhwa on your desktop");
        titleLabel.getStyleClass().add("welcome-title");
        titleLabel.setWrapText(true);
        Label subtitleLabel = new Label(
                "Open an image, PDF or CBZ, detect the dialogue, clean the bubbles, "
                        + "translate into Spanish or English and export in the same format.");
        subtitleLabel.getStyleClass().add("welcome-tagline");
        subtitleLabel.setWrapText(true);

        // Boton principal: lleva a la pagina principal (workspace) en lugar del editor directo
        Button openWorkspaceButton = new Button("Open Workspace");
        openWorkspaceButton.getStyleClass().addAll("button", "button-primary", "button-large");
        openWorkspaceButton.setMaxWidth(Double.MAX_VALUE);
        openWorkspaceButton.setOnAction(event -> this.screenController.showMainScreen());

        // Acciones de cuenta
        Button loginButton = new Button("Sign In");
        loginButton.getStyleClass().addAll("button", "button-secondary", "button-large");
        loginButton.setMaxWidth(Double.MAX_VALUE);
        loginButton.setOnAction(event -> this.screenController.showLoginScreen());

        Button createAccountButton = new Button("Create Account");
        createAccountButton.getStyleClass().addAll("button", "button-ghost", "button-large");
        createAccountButton.setMaxWidth(Double.MAX_VALUE);
        createAccountButton.setOnAction(event -> this.screenController.showRegisterScreen());

        Label serviceHint = new Label(
                "The local OCR and inpainting services start automatically with the application.");
        serviceHint.getStyleClass().add("hint-label");
        serviceHint.setWrapText(true);

        VBox startPanel = new VBox(12, eyebrowLabel, titleLabel, subtitleLabel,
                openWorkspaceButton, loginButton, createAccountButton, serviceHint);
        startPanel.getStyleClass().add("welcome-panel");
        startPanel.setPrefWidth(360);
        startPanel.setMinWidth(260);
        startPanel.setMaxWidth(420);

        // Panel derecho con las capacidades principales de la aplicacion
        Label includedLabel = new Label("INCLUDED");
        includedLabel.getStyleClass().add("field-label");
        VBox featuresPanel = new VBox(4, includedLabel,
                createFeatureRow("Local OCR", "Japanese and Korean bubble detection on your machine."),
                createFeatureRow("Smart inpainting", "Removes only the original text, preserving the artwork."),
                createFeatureRow("Free local AI", "Pick and download a free translation model right from the app."),
                createFeatureRow("Cloud optional", "Add Claude, Gemini, DeepL or Google only if you want them."),
                createFeatureRow("Editable output", "Review and edit every translation before exporting."));
        featuresPanel.getStyleClass().add("welcome-panel");
        featuresPanel.setPrefWidth(390);
        featuresPanel.setMinWidth(260);
        featuresPanel.setMaxWidth(430);

        // FlowPane acomoda ambos paneles en columna si la ventana es estrecha
        FlowPane panels = new FlowPane(18, 18, startPanel, featuresPanel);
        panels.setAlignment(Pos.CENTER);
        panels.setPadding(new Insets(24, 20, 24, 20));

        // Contenedor desplazable para ventanas pequenas
        ScrollPane scroll = new ScrollPane(panels);
        scroll.setFitToWidth(true);
        scroll.setPannable(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // Barra inferior con un mensaje breve y claro
        HBox footer = new HBox();
        footer.getStyleClass().add("status-bar");
        footer.setAlignment(Pos.CENTER_LEFT);
        Label footerLabel = new Label(
                "Works privately on your computer  ·  Free local translation  ·  Cloud services optional");
        footerLabel.getStyleClass().add("hint-label");
        footerLabel.setWrapText(true);
        footer.getChildren().add(footerLabel);

        // Orden visual de la ventana de inicio
        this.getChildren().addAll(topBar, scroll, footer);
    }

    /**
     * Crea una fila compacta con titulo y descripcion de una capacidad.
     * @param title titulo visible de la capacidad
     * @param text descripcion breve
     * @return HBox estilizada como fila de caracteristica
     */
    private HBox createFeatureRow(String title, String text) {
        // Marcador de vineta con el color de acento
        Label dotLabel = new Label("●");
        dotLabel.getStyleClass().add("feature-dot");
        // Titulo y descripcion de la capacidad
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("feature-title");
        Label textLabel = new Label(text);
        textLabel.getStyleClass().add("feature-text");
        textLabel.setWrapText(true);
        VBox textBox = new VBox(1, titleLabel, textLabel);
        HBox.setHgrow(textBox, Priority.ALWAYS);
        textBox.setMinWidth(0);
        HBox row = new HBox(10, dotLabel, textBox);
        row.getStyleClass().add("feature-row");
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }
}
