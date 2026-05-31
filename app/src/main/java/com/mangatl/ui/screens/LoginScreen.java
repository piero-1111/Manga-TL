package com.mangatl.ui.screens;

// Importamos VBox para crear un contenedor vertical de componentes.

import com.mangatl.controllers.AuthController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

// Importamos Label para mostrar el titulo y mensajes de error.
// Importamos TextField para recibir el email del usuario.
// Importamos PasswordField para recibir la contraseña de forma segura (oculta).
// Importamos Button para crear el boton de login.
// Importamos Pos para centrar el contenido del VBox.
// Importamos Insets para agregar padding alrededor del contenido.
// Importamos AuthController para conectar los eventos de login.

/**
 * LoginScreen es la pantalla de autenticacion de usuarios existentes.
 * Recibe email y contraseña, valida que no estén vacios y llamaa
 * AuthController para iniciar el flujo de login.
 */
public class LoginScreen extends VBox {

    // Referencia al controlador de autenticacion para manejar el login.
    private final AuthController authController;
    // Campo de texto para capturar el email del usuario.
    private final TextField emailField;
    // Campo de contraseña para capturar la contraseña del usuario de forma segura.
    private final PasswordField passwordField;
    // Label para mostrar mensajes de error al usuario cuando hay validacion fallida.
    private final Label errorLabel;

    /**
     * Construye la pantalla de login con todos los componentes visuales.
     * Inicializa los campos, el boton y configura los listeners necesarios.
     * @param authController controlador de autenticacion para manejar el login
     */
    public LoginScreen(AuthController authController) {
        // Guardamos la referencia del controlador para usarla en los eventos.
        this.authController = authController;
        // Configuramos la alineacion del VBox al centro.
        this.setAlignment(Pos.CENTER);
        // Configuramos el espaciado vertical entre componentes.
        this.setSpacing(12);
        // Configuramos el padding alrededor del contenido para evitar edges.
        this.setPadding(new Insets(20));

        // Creamos el label del titulo para identificar la pantalla.
        Label titleLabel = new Label("Login");
        // Creamos el campo de email para que el usuario ingrese su correo.
        this.emailField = new TextField();
        // Configuramos el prompt text para indicar que es el campo de email.
        this.emailField.setPromptText("Email");
        // Creamos el campo de contraseña para capturar la contraseña de forma oculta.
        this.passwordField = new PasswordField();
        // Configuramos el prompt text para indicar que es el campo de contraseña.
        this.passwordField.setPromptText("Password");

        // Creamos el boton de login para enviar las credenciales.
        Button loginButton = new Button("Login");
        // Configuramos la accion del boton cuando se presiona.
        loginButton.setOnAction(event -> this.handleLoginButtonClick());

        // Creamos el label de error inicialmente vacio.
        this.errorLabel = new Label();
        // Hacemos el label de error invisible al inicio porque no hay errores aun.
        this.errorLabel.setVisible(false);
        // Configuramos el color del texto de error para que sea rojo.
        this.errorLabel.setStyle("-fx-text-fill: red;");

        // Agregamos todos los componentes al VBox en orden visual.
        this.getChildren().addAll(titleLabel, emailField, passwordField, loginButton, errorLabel);
    }

    /**
     * Maneja el evento del boton Login validando y procesando la autenticacion.
     * Valida que email y password no esten vacios antes de llamar al controlador.
     */
    private void handleLoginButtonClick() {
        // Obtenemos el email del campo de texto.
        String email = this.emailField.getText();
        // Obtenemos la contraseña del campo de contraseña.
        String password = this.passwordField.getText();

        // Validamos que el email no sea vacio ni solo espacios en blanco.
        if (email == null || email.trim().isEmpty()) {
            // Mostramos el label de error si esta vacio.
            this.errorLabel.setText("Please fill in all fields");
            this.errorLabel.setVisible(true);
            // Terminamos el metodo sin procesar el login.
            return;
        }

        // Validamos que la contraseña no sea vacia ni solo espacios en blanco.
        if (password == null || password.trim().isEmpty()) {
            // Mostramos el label de error si esta vacio.
            this.errorLabel.setText("Please fill in all fields");
            this.errorLabel.setVisible(true);
            // Terminamos el metodo sin procesar el login.
            return;
        }

        // Ocultamos el label de error porque la validacion fue correcta.
        this.errorLabel.setVisible(false);
        // Llamamos al controlador de autenticacion para procesar el login.
        this.authController.handleLogin(email, password);
    }
}

