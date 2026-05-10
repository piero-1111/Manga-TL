package com.mangatl.ui.screens;
// Importamos Pos para poder centrar el contenido dentro del BorderPane.
import javafx.geometry.Pos;
// Importamos Label para mostrar un texto simple como contenido principal de la pantalla.
import javafx.scene.control.Label;
// Importamos BorderPane porque esta pantalla necesita una estructura con centro definido.
import javafx.scene.layout.BorderPane;
/**
 * SettingsScreen representa la pantalla de configuracion donde mas adelante se
 * agruparan las preferencias del usuario y los ajustes de la aplicacion.
 */
public class SettingsScreen extends BorderPane {
    /**
     * Construye la pantalla de configuracion y coloca un mensaje centrado para
     * dejar lista la vista base de ajustes sin agregar logica aun.
     */
    public SettingsScreen() {
        // Creamos el label central para identificar rapidamente la pantalla de configuracion.
        Label centerLabel = new Label("Settings Screen");
        // Centramos el label dentro del BorderPane para mantener la composicion visual limpia.
        BorderPane.setAlignment(centerLabel, Pos.CENTER);
        // Asignamos el label al centro del BorderPane para usar la zona principal de la vista.
        this.setCenter(centerLabel);
    }
}
