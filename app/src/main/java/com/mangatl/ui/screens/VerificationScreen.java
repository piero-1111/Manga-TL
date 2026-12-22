package com.mangatl.ui.screens;

import com.mangatl.controllers.AuthController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * VerificationScreen es la pantalla de verificacion de email del usuario.
 * Recibe un codigo enviado al email y lo valida llamando a AuthController.
 * Muestra el email al que se envio el codigo para confirmacion del usuario.
 */
public class VerificationScreen extends VBox {

    // Referencia al controlador de autenticacion para manejar la verificacion
    private final AuthController authController;
    // Email del usuario al que se envio el codigo de verificacion
    private final String email;
    // Campo de texto para capturar el codigo de verificacion del usuario
    private final TextField codeField;
    // Label para mostrar mensajes de error al usuario cuando hay validacion fallida
    private final Label errorLabel;

    /**
     * Construye la pantalla de verificacion con todos los componentes visuales.
     * Muestra el email al que se envio el codigo para confirmacion.
     * @param authController controlador de autenticacion para manejar la verificacion
     * @param email direccion de correo a la que se envio el codigo
     */
    public VerificationScreen(AuthController authController, String email) {
        // Guardamos la referencia del controlador para usarla en los eventos
        this.authController = authController;
        this.email = email;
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

        // Titulo, subtitulo y email de destino
        Label titleLabel = new Label("Verify your email");
        titleLabel.getStyleClass().add("auth-title");
        Label emailLabel = new Label("A verification code was sent to " + this.email);
        emailLabel.getStyleClass().add("auth-subtitle");
        emailLabel.setWrapText(true);
        VBox titleBox = new VBox(4, titleLabel, emailLabel);

        // Campo para el codigo de verificacion
        Label codeLabel = new Label("VERIFICATION CODE");
        codeLabel.getStyleClass().add("field-label");
        this.codeField = new TextField();
        this.codeField.setPromptText("Enter the 6-digit code");
        VBox codeBox = new VBox(5, codeLabel, this.codeField);

        // Label de error inicialmente oculto y sin ocupar espacio
        this.errorLabel = new Label();
        this.errorLabel.getStyleClass().add("error-label");
        this.errorLabel.setVisible(false);
        this.errorLabel.setManaged(false);

        // Boton principal de verificacion a todo el ancho
        Button verifyButton = new Button("Verify Email");
        verifyButton.getStyleClass().addAll("button", "button-primary");
        verifyButton.setMaxWidth(Double.MAX_VALUE);
        verifyButton.setOnAction(event -> this.handleVerifyButtonClick());

        // Agregamos todos los componentes a la tarjeta en orden visual
        card.getChildren().addAll(brandRow, titleBox, codeBox, this.errorLabel, verifyButton);
        this.getChildren().add(card);
    }

    /**
     * Maneja el evento del boton Verify validando y procesando la verificacion.
     * Valida que el codigo no este vacio antes de llamar al controlador.
     */
    private void handleVerifyButtonClick() {
        // Obtenemos el codigo del campo de texto
        String code = this.codeField.getText();

        // Validamos que el codigo no sea vacio ni solo espacios en blanco
        if (code == null || code.trim().isEmpty()) {
            showError("Please enter the verification code");
            return;
        }

        // Ocultamos el error y delegamos la verificacion en el controlador
        clearError();
        if (!this.authController.handleVerification(this.email, code)) {
            showError("Incorrect verification code");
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
