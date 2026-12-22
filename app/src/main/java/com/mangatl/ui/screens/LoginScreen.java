package com.mangatl.ui.screens;

import com.mangatl.config.AppConfig;
import com.mangatl.controllers.AuthController;
import com.mangatl.controllers.ScreenController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * LoginScreen es la pantalla de autenticacion de usuarios existentes.
 * Recibe email y contrasena, valida que no esten vacios y llama a
 * AuthController para iniciar el flujo de login.
 */
public class LoginScreen extends VBox {

    // Referencia al controlador de autenticacion para manejar el login
    private final AuthController authController;
    // Referencia al controlador de pantallas para volver atras
    private final ScreenController screenController;
    // Campo de texto para capturar el email del usuario
    private final TextField emailField;
    // Campo de contrasena para capturar la contrasena del usuario de forma segura
    private final PasswordField passwordField;
    // Label para mostrar mensajes de error al usuario cuando hay validacion fallida
    private final Label errorLabel;

    /**
     * Construye la pantalla de login con todos los componentes visuales.
     * Inicializa los campos, el boton y configura los listeners necesarios.
     * @param authController controlador de autenticacion para manejar el login
     * @param screenController controlador de navegacion para volver a la pantalla de bienvenida
     */
    public LoginScreen(AuthController authController, ScreenController screenController) {
        // Guardamos la referencia del controlador para usarla en los eventos
        this.authController = authController;
        this.screenController = screenController;
        // Fondo oscuro degradado y contenido centrado
        this.getStyleClass().add("auth-root");
        this.setAlignment(Pos.CENTER);
        this.setPadding(new Insets(20));

        // Tarjeta central que agrupa la marca y el formulario
        VBox card = new VBox(12);
        card.getStyleClass().add("auth-card");
        card.setPrefWidth(400);
        card.setMaxWidth(400);
        card.setAlignment(Pos.TOP_LEFT);

        // Cabecera de marca de la aplicacion
        Label markLabel = new Label("MT");
        markLabel.getStyleClass().add("brand-mark");
        Label brandLabel = new Label("MangaTL");
        brandLabel.getStyleClass().add("brand-title");
        HBox brandRow = new HBox(10, markLabel, brandLabel);
        brandRow.setAlignment(Pos.CENTER_LEFT);

        // Titulo y subtitulo de la pantalla
        Label titleLabel = new Label("Welcome back");
        titleLabel.getStyleClass().add("auth-title");
        Label subtitleLabel = new Label("Sign in to continue translating your manga and manhwa.");
        subtitleLabel.getStyleClass().add("auth-subtitle");
        VBox titleBox = new VBox(4, titleLabel, subtitleLabel);

        // Campo de email con su etiqueta
        Label emailLabel = new Label("EMAIL");
        emailLabel.getStyleClass().add("field-label");
        this.emailField = new TextField();
        this.emailField.setPromptText("you@example.com");
        VBox emailBox = new VBox(5, emailLabel, this.emailField);

        // Campo de contrasena con su etiqueta
        Label passwordLabel = new Label("PASSWORD");
        passwordLabel.getStyleClass().add("field-label");
        this.passwordField = new PasswordField();
        this.passwordField.setPromptText("Enter your password");
        VBox passwordBox = new VBox(5, passwordLabel, this.passwordField);

        // Label de error inicialmente oculto y sin ocupar espacio
        this.errorLabel = new Label();
        this.errorLabel.getStyleClass().add("error-label");
        this.errorLabel.setVisible(false);
        this.errorLabel.setManaged(false);

        // Boton principal de login a todo el ancho
        Button loginButton = new Button("Sign In");
        loginButton.getStyleClass().addAll("button", "button-primary");
        loginButton.setMaxWidth(Double.MAX_VALUE);
        loginButton.setOnAction(event -> this.handleLoginButtonClick());

        // Indicacion de acceso local: solo mostramos la clave por defecto si no hay una personalizada
        AppConfig loginConfig = AppConfig.get();
        String hintText = loginConfig.hasCustomPassword()
                ? "Use the local password you set in Settings > Security."
                : "First run: default local password is " + loginConfig.getDemoPassword()
                        + ". Change it in Settings > Security.";
        Label hintLabel = new Label(hintText);
        hintLabel.getStyleClass().add("hint-label");
        hintLabel.setWrapText(true);

        // Boton secundario para volver a la portada
        Button backButton = new Button("Back to home");
        backButton.getStyleClass().add("button-ghost");
        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setOnAction(event -> this.screenController.showWelcomeScreen());

        // Agregamos todos los componentes a la tarjeta en orden visual
        card.getChildren().addAll(brandRow, titleBox, emailBox, passwordBox, this.errorLabel,
                loginButton, hintLabel, backButton);
        this.getChildren().add(card);
    }

    /**
     * Maneja el evento del boton Login validando y procesando la autenticacion.
     * Valida que email y password no esten vacios antes de llamar al controlador.
     */
    private void handleLoginButtonClick() {
        // Obtenemos el email y la contrasena de los campos
        String email = this.emailField.getText();
        String password = this.passwordField.getText();

        // Validamos que ambos campos tengan contenido
        if (email == null || email.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            showError("Please fill in all fields");
            return;
        }

        // Ocultamos el error y delegamos la autenticacion en el controlador
        clearError();
        if (!this.authController.handleLogin(email, password)) {
            showError("Incorrect email or password");
        }
    }

    /**
     * Muestra un mensaje de error visible en la tarjeta.
     * @param message texto de error a mostrar
     */
    private void showError(String message) {
        this.errorLabel.setText(message);
        this.errorLabel.setVisible(true);
        this.errorLabel.setManaged(true);
    }

    /**
     * Oculta el mensaje de error de la tarjeta.
     */
    private void clearError() {
        this.errorLabel.setVisible(false);
        this.errorLabel.setManaged(false);
    }
}
