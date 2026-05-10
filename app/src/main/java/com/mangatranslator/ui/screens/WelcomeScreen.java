package com.mangatranslator.ui.screens;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * WelcomeScreen representa la pantalla de bienvenida inicial de la aplicacion y centraliza
 * una presentacion simple del producto con accesos visibles a crear cuenta e iniciar sesion.
 */
public class WelcomeScreen extends VBox {

    /**
     * Construye la pantalla de bienvenida, crea sus controles visuales y configura
     * la distribucion vertical centrada para mantener una primera vista limpia.
     * @param none este constructor no recibe parametros porque arma la vista con contenido fijo inicial.
     * @return no devuelve valor porque inicializa el estado visual del componente actual.
     */
    public WelcomeScreen() {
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

        // Agregamos los nodos al contenedor en orden visual para construir la jerarquia de la pantalla.
        this.getChildren().addAll(titleLabel, subtitleLabel, createAccountButton, loginButton);
    }
}

