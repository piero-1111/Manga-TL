package com.mangatl.controllers;

// Importamos BorderPane porque el controlador recibira y manipulera la raiz de la UI.
import javafx.scene.layout.BorderPane;
// Importamos las pantallas para poder instanciarlas cuando se necesite mostrar cada vista.
import com.mangatl.ui.screens.WelcomeScreen;
import com.mangatl.ui.screens.MainScreen;
import com.mangatl.ui.screens.EditorScreen;
import com.mangatl.ui.screens.SettingsScreen;
// Importamos SLF4J Logger para registrar cambios de pantalla y eventos importantes.
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ScreenController gestiona la navegacion entre pantallas dentro de la aplicacion.
 * Recibe una raiz (`BorderPane`) y expone metodos para mostrar cada pantalla en el centro.
 */
public class ScreenController {

    // Logger para registrar eventos de navegacion y facilitar el debug en produccion.
    private static final Logger logger = LoggerFactory.getLogger(ScreenController.class);
    // Referencia al BorderPane principal donde se colocaran las pantallas en el centro.
    private final BorderPane rootPane;

    /**
     * Construye el controlador de pantallas y guarda la referencia al BorderPane principal.
     * @param rootPane el BorderPane que actua como contenedor principal de la UI
     */
    public ScreenController(BorderPane rootPane) {
        // Asignamos la referencia del BorderPane recibido al atributo interno.
        this.rootPane = rootPane;
        // Registramos la creacion del controlador para facilitar rastreo en logs.
        logger.info("ScreenController inicializado con BorderPane principal");
    }

    /**
     * Muestra la pantalla de bienvenida en el centro del BorderPane principal.
     * Crea una nueva instancia de `WelcomeScreen` y la coloca con `setCenter()`.
     */
    public void showWelcomeScreen() {
        // Instanciamos la vista de bienvenida para mostrar contenido inicial.
        // Pasamos el controlador actual al constructor para que la pantalla pueda navegar.
        WelcomeScreen welcome = new WelcomeScreen(this);
        // Colocamos la vista en el area central del BorderPane.
        this.rootPane.setCenter(welcome);
        // Registramos el cambio de pantalla en el log para auditoria y debug.
        logger.info("Navegacion: mostrando WelcomeScreen");
    }

    /**
     * Muestra la pantalla principal (MainScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `MainScreen` y la coloca con `setCenter()`.
     */
    public void showMainScreen() {
        // Instanciamos la pantalla principal para la navegacion principal de la app.
        MainScreen main = new MainScreen();
        // Asignamos la pantalla al centro del BorderPane para que sea visible.
        this.rootPane.setCenter(main);
        // Registramos el evento de navegacion en el logger.
        logger.info("Navegacion: mostrando MainScreen");
    }

    /**
     * Muestra la pantalla de edicion (EditorScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `EditorScreen` y la coloca con `setCenter()`.
     */
    public void showEditorScreen() {
        // Instanciamos la vista de edicion para permitir futuras acciones de traduccion.
        EditorScreen editor = new EditorScreen();
        // Colocamos la vista de edicion en el centro del BorderPane.
        this.rootPane.setCenter(editor);
        // Registramos el cambio para poder rastrear el flujo de usuario.
        logger.info("Navegacion: mostrando EditorScreen");
    }

    /**
     * Muestra la pantalla de configuracion (SettingsScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `SettingsScreen` y la coloca con `setCenter()`.
     */
    public void showSettingsScreen() {
        // Instanciamos la pantalla de ajustes para mostrar opciones al usuario.
        SettingsScreen settings = new SettingsScreen();
        // Establecemos la vista de ajustes en el area central del BorderPane.
        this.rootPane.setCenter(settings);
        // Registramos el evento de navegacion en los logs.
        logger.info("Navegacion: mostrando SettingsScreen");
    }
}

