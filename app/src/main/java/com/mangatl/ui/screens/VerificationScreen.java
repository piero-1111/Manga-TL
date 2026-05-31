package com.mangatl.ui.screens;

// Importamos VBox para crear un contenedor vertical de componentes.

import com.mangatl.controllers.AuthController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

// Importamos Label para mostrar el titulo, email y mensajes de error.
// Importamos TextField para recibir el codigo de verificacion.
// Importamos Button para crear el boton de verificacion.
// Importamos Pos para centrar el contenido del VBox.
// Importamos Insets para agregar padding alrededor del contenido.
// Importamos AuthController para conectar los eventos de verificacion.

/**
 * VerificationScreen es la pantalla de verificacion de email del usuario.
 * Recibe un codigo enviado al email y lo valida llamando a AuthController.
 * Muestra el email al que se envio el codigo para confirmacion del usuario.
 */
public class VerificationScreen extends VBox {

    // Referencia al controlador de autenticacion para manejar la verificacion.
    private final AuthController authController;
    // Email del usuario al que se envio el codigo de verificacion.
    private final String email;
    // Campo de texto para capturar el codigo de verificacion del usuario.
    private final TextField codeField;
    // Label para mostrar mensajes de error al usuario cuando hay validacion fallida.
    private final Label errorLabel;

    /**
     * Construye la pantalla de verificacion con todos los componentes visuales.
     * Muestra el email al que se envio el codigo para confirmacion.
     * @param authController controlador de autenticacion para manejar la verificacion
     * @param email direccion de correo a la que se envio el codigo
     */
    public VerificationScreen(AuthController authController, String email) {
        // Guardamos la referencia del controlador para usarla en los eventos.
        this.authController = authController;
        // Guardamos el email para poder mostrarlo y usarlo en la verificacion.
        this.email = email;
        // Configuramos la alineacion del VBox al centro.
        this.setAlignment(Pos.CENTER);
        // Configuramos el espaciado vertical entre componentes.
        this.setSpacing(12);
        // Configuramos el padding alrededor del contenido para evitar edges.
        this.setPadding(new Insets(20));

        // Creamos el label del titulo para identificar la pantalla.
        Label titleLabel = new Label("Verify your email");
        // Creamos el label que muestra el email al que se envio el codigo.
        Label emailLabel = new Label("A code was sent to: " + this.email);
        // Creamos el campo de texto para que el usuario ingrese el codigo.
        this.codeField = new TextField();
        // Configuramos el prompt text para indicar que es el campo de codigo.
        this.codeField.setPromptText("Enter code");

        // Creamos el boton de verificacion para enviar el codigo.
        Button verifyButton = new Button("Verify");
        // Configuramos la accion del boton cuando se presiona.
        verifyButton.setOnAction(event -> this.handleVerifyButtonClick());

        // Creamos el label de error inicialmente vacio.
        this.errorLabel = new Label();
        // Hacemos el label de error invisible al inicio porque no hay errores aun.
        this.errorLabel.setVisible(false);
        // Configuramos el color del texto de error para que sea rojo.
        this.errorLabel.setStyle("-fx-text-fill: red;");

        // Agregamos todos los componentes al VBox en orden visual.
        this.getChildren().addAll(titleLabel, emailLabel, codeField, verifyButton, errorLabel);
    }

    /**
     * Maneja el evento del boton Verify validando y procesando la verificacion.
     * Valida que el codigo no este vacio antes de llamar al controlador.
     */
    private void handleVerifyButtonClick() {
        // Obtenemos el codigo del campo de texto.
        String code = this.codeField.getText();

        // Validamos que el codigo no sea vacio ni solo espacios en blanco.
        if (code == null || code.trim().isEmpty()) {
            // Mostramos el label de error si esta vacio.
            this.errorLabel.setText("Please enter the code");
            this.errorLabel.setVisible(true);
            // Terminamos el metodo sin procesar la verificacion.
            return;
        }

        // Ocultamos el label de error porque la validacion fue correcta.
        this.errorLabel.setVisible(false);
        // Llamamos al controlador de autenticacion para procesar la verificacion.
        this.authController.handleVerification(this.email, code);
    }
}

