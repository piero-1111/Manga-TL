package com.mangatl.ui.screens;
// Importamos Pos para poder centrar el contenido dentro del BorderPane.
import javafx.geometry.Pos;
// Importamos Label para mostrar un texto simple como contenido principal de la pantalla.
import javafx.scene.control.Label;
// Importamos BorderPane porque esta pantalla necesita una estructura con centro definido.
import javafx.scene.layout.BorderPane;
/**
 * EditorScreen representa la pantalla de edicion donde mas adelante se
 * mostrara el flujo principal de revision y ajuste de traducciones.
 */
public class EditorScreen extends BorderPane {
    /**
     * Construye la pantalla de edicion y coloca un mensaje centrado para
     * dejar lista la vista base del editor sin agregar logica aun.
     */
    public EditorScreen() {
        // Creamos el label central para identificar rapidamente la pantalla de edicion.
        Label centerLabel = new Label("Editor Screen");
        // Centramos el label dentro del BorderPane para mantener la composicion visual limpia.
        BorderPane.setAlignment(centerLabel, Pos.CENTER);
        // Asignamos el label al centro del BorderPane para usar la zona principal de la vista.
        this.setCenter(centerLabel);
    }
}
