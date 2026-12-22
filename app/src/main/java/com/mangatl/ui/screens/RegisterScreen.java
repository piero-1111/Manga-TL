package com.mangatl.ui.screens;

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
 * RegisterScreen es la pantalla de registro de nuevos usuarios.
 * Recibe email y contrasena, valida que no esten vacios y llama a
 * AuthController para iniciar el flujo de registro y verificacion.
 */
public class RegisterScreen extends VBox {

    // Referencia al controlador de autenticacion para manejar el registro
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
     * Construye la pantalla de registro con todos los componentes visuales.
     * Inicializa los campos, el boton y configura los listeners necesarios.
     * @param authController controlador de autenticacion para manejar el registro
     * @param screenController controlador de navegacion para volver a la pantalla de bienvenida
     */
    public RegisterScreen(AuthController authController, ScreenController screenController) {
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
        Label titleLabel = new Label("Create your account");
        titleLabel.getStyleClass().add("auth-title");
        Label subtitleLabel = new Label(
                "Start translating manga and manhwa. You will verify your email with a code.");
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
        this.passwordField.setPromptText("Choose a password");
        VBox passwordBox = new VBox(5, passwordLabel, this.passwordField);

        // Label de error inicialmente oculto y sin ocupar espacio
        this.errorLabel = new Label();
        this.errorLabel.getStyleClass().add("error-label");
        this.errorLabel.setVisible(false);
        this.errorLabel.setManaged(false);

        // Boton principal de registro a todo el ancho
        Button registerButton = new Button("Create Account");
        registerButton.getStyleClass().addAll("button", "button-primary");
        registerButton.setMaxWidth(Double.MAX_VALUE);
        registerButton.setOnAction(event -> this.handleRegisterButtonClick());

        // Boton secundario para volver a la portada
        Button backButton = new Button("Back to home");
        backButton.getStyleClass().add("button-ghost");
        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setOnAction(event -> this.screenController.showWelcomeScreen());

        // Agregamos todos los componentes a la tarjeta en orden visual
        card.getChildren().addAll(brandRow, titleBox, emailBox, passwordBox, this.errorLabel,
                registerButton, backButton);
        this.getChildren().add(card);
    }

    /**
     * Maneja el evento del boton Register validando y procesando el registro.
     * Valida que email y password no esten vacios antes de llamar al controlador.
     */
    private void handleRegisterButtonClick() {
        // Obtenemos el email y la contrasena de los campos
        String email = this.emailField.getText();
        String password = this.passwordField.getText();

        // Validamos que ambos campos tengan contenido
        if (email == null || email.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            showError("Please fill in all fields");
            return;
        }

        // Ocultamos el error y delegamos el registro en el controlador
        clearError();
        if (!this.authController.handleRegister(email, password)) {
            showError("Registration failed. Check the email and try again.");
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
