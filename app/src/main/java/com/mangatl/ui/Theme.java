package com.mangatl.ui;

import javafx.scene.Scene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;

/**
 * Theme carga la hoja de estilos global de la aplicacion sobre la escena principal.
 * Centralizar la carga evita duplicar rutas de recursos en cada pantalla.
 */
public final class Theme {

    // Logger para avisar si la hoja de estilos no esta disponible
    private static final Logger logger = LoggerFactory.getLogger(Theme.class);
    // Ruta del recurso CSS dentro del classpath
    private static final String STYLESHEET_RESOURCE = "/com/mangatl/ui/theme.css";

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private Theme() {
        // No se instancia
    }

    /**
     * Registra la hoja de estilos de MangaTL en la escena indicada.
     * Si el recurso no existe, registra una advertencia y deja la escena sin cambios.
     * @param scene escena principal de JavaFX
     */
    public static void apply(Scene scene) {
        if (scene == null) {
            return;
        }
        URL resource = Theme.class.getResource(STYLESHEET_RESOURCE);
        if (resource == null) {
            logger.warn("No se encontro la hoja de estilos {}", STYLESHEET_RESOURCE);
            return;
        }
        String url = resource.toExternalForm();
        // Evitamos agregar la misma hoja dos veces si la escena ya la tiene
        if (!scene.getStylesheets().contains(url)) {
            scene.getStylesheets().add(url);
        }
    }
}
