package com.mangatl.ui.screens;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
// Importamos ScreenController para poder navegar desde esta pantalla hacia otras vistas.
import com.mangatl.controllers.ScreenController;

/**
 * WelcomeScreen representa la pantalla de bienvenida inicial de la aplicacion y centraliza
 * una presentacion simple del producto con accesos visibles a crear cuenta e iniciar sesion.
 */
public class WelcomeScreen extends VBox {

    // Referencia al controlador de pantallas para poder navegar hacia otras vistas desde los botones.
    private final ScreenController screenController;

    /**
     * Construye la pantalla de bienvenida, crea sus controles visuales y configura
     * la distribucion vertical centrada para mantener una primera vista limpia.
     * @param screenController el controlador que gestiona la navegacion entre pantallas
     */
    public WelcomeScreen(ScreenController screenController) {
        // Guardamos la referencia del controlador para poder usarlo en los botones.
        this.screenController = screenController;
        // Configuramos la alineacion al centro para que todos los elementos queden equilibrados en la pantalla.
        this.setAlignment(Pos.CENTER);
        // Definimos un espacio vertical uniforme para mejorar legibilidad visual entre controles.
        this.setSpacing(12);

        // Creamos el titulo principal de la aplicacion para identificar claramente el producto.
        Label titleLabel = new Label("MangaTL");
        // Creamos el subtitulo descriptivo para comunicar el proposito principal de la herramienta.
        Label subtitleLabel = new Label("Traduccion automatica de manga y manhwa");
        // Creamos el boton de alta para preparar el flujo de registro que se conectara despues.
        Button createAccountButton = new Button("Create Account");
        // Creamos el boton de acceso para reservar el lugar del flujo de autenticacion futuro.
        Button loginButton = new Button("Login");

        // Conectamos el boton de crear cuenta a la navegacion hacia MainScreen.
        createAccountButton.setOnAction(event -> this.screenController.showMainScreen());
        // Conectamos el boton de login a la navegacion hacia MainScreen (por ahora mismo destino).
        loginButton.setOnAction(event -> this.screenController.showMainScreen());

        // Agregamos los nodos al contenedor en orden visual para construir la jerarquia de la pantalla.
        this.getChildren().addAll(titleLabel, subtitleLabel, createAccountButton, loginButton);
    }
}


