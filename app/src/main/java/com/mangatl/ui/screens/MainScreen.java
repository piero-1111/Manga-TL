package com.mangatl.ui.screens;

// Importamos Pos para poder centrar el contenido dentro del BorderPane.

import com.mangatl.controllers.ScreenController;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;

// Importamos Label para mostrar un texto simple como contenido principal de la pantalla.
// Importamos Button para crear los botones de navegacion en la barra superior.
// Importamos BorderPane porque esta pantalla necesita una estructura con centro definido.
// Importamos HBox para crear la barra horizontal de navegacion en el top.
// Importamos ScreenController para poder navegar desde esta pantalla hacia otras vistas.

/**
 * MainScreen representa la pantalla principal de la aplicacion y reserva el espacio central
 * para el contenido futuro de navegacion, manteniendo la estructura visual simple por ahora.
 */
public class MainScreen extends BorderPane {

    // Referencia al controlador de pantallas para poder navegar desde los botones de la barra.
    private final ScreenController screenController;

    /**
     * Construye la pantalla principal y coloca un mensaje centrado para validar
     * la navegacion basica mientras todavia no existe contenido funcional.
     * @param screenController el controlador que gestiona la navegacion entre pantallas
     */
    public MainScreen(ScreenController screenController) {
        // Guardamos la referencia del controlador para poder usarlo en los botones.
        this.screenController = screenController;
        // Creamos la barra de navegacion horizontal para agrupar los botones del top.
        HBox topBar = new HBox();
        // Configuramos el espacio uniforme entre botones en la barra de navegacion.
        topBar.setSpacing(10);
        // Alineamos los botones al inicio (izquierda) de la barra.
        topBar.setAlignment(Pos.CENTER_LEFT);

        // Creamos el boton Home para navegar a la pantalla de bienvenida.
        Button homeButton = new Button("Home");
        // Creamos el boton Editor para navegar a la pantalla de edicion de traducciones.
        Button editorButton = new Button("Editor");
        // Creamos el boton Settings para navegar a la pantalla de configuracion.
        Button settingsButton = new Button("Settings");

        // Conectamos el boton Home a la navegacion hacia WelcomeScreen.
        homeButton.setOnAction(event -> this.screenController.showWelcomeScreen());
        // Conectamos el boton Editor a la navegacion hacia EditorScreen.
        editorButton.setOnAction(event -> this.screenController.showEditorScreen());
        // Conectamos el boton Settings a la navegacion hacia SettingsScreen.
        settingsButton.setOnAction(event -> this.screenController.showSettingsScreen());

        // Agregamos los tres botones a la barra de navegacion.
        topBar.getChildren().addAll(homeButton, editorButton, settingsButton);
        // Colocamos la barra de navegacion en la parte superior del BorderPane.
        this.setTop(topBar);

        // Creamos el label central para mostrar el nombre de la pantalla de forma clara.
        Label centerLabel = new Label("Main Screen");
        // Centramos el label dentro del BorderPane para que quede visualmente equilibrado.
        BorderPane.setAlignment(centerLabel, Pos.CENTER);
        // Asignamos el label al centro del BorderPane para que ocupe el area principal.
        this.setCenter(centerLabel);
    }
}


