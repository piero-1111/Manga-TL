package com.mangatl.ui.screens;

// Importamos Pos para poder centrar el contenido dentro del BorderPane.
import javafx.geometry.Pos;
// Importamos Label para mostrar un texto simple como contenido principal de la pantalla.
import javafx.scene.control.Label;
// Importamos BorderPane porque esta pantalla necesita una estructura con centro definido.
import javafx.scene.layout.BorderPane;

/**
 * MainScreen representa la pantalla principal de la aplicacion y reserva el espacio central
 * para el contenido futuro de navegacion, manteniendo la estructura visual simple por ahora.
 */
public class MainScreen extends BorderPane {

    /**
     * Construye la pantalla principal y coloca un mensaje centrado para validar
     * la navegacion basica mientras todavia no existe contenido funcional.
     */
    public MainScreen() {
        // Creamos el label central para mostrar el nombre de la pantalla de forma clara.
        Label centerLabel = new Label("Main Screen");
        // Centramos el label dentro del BorderPane para que quede visualmente equilibrado.
        BorderPane.setAlignment(centerLabel, Pos.CENTER);
        // Asignamos el label al centro del BorderPane para que ocupe el area principal.
        this.setCenter(centerLabel);
    }
}


