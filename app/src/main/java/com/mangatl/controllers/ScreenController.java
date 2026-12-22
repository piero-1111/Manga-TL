package com.mangatl.controllers;

// Importamos BorderPane porque el controlador recibira y manipulera la raiz de la UI.

import com.mangatl.services.AuthService;
import com.mangatl.services.FlaskClient; // Importamos FlaskClient para pasar al EditorScreen
import com.mangatl.ui.screens.*;
import javafx.scene.layout.BorderPane;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Importamos las pantallas para poder instanciarlas cuando se necesite mostrar cada vista.
// Importamos pantallas de autenticacion para flujos de registro/login/verificacion.
// Importamos AuthController para manejar llamadas desde pantallas de autenticacion.
// Importamos SLF4J Logger para registrar cambios de pantalla y eventos importantes.

/**
 * ScreenController gestiona la navegacion entre pantallas dentro de la aplicacion.
 * Recibe una raiz (`BorderPane`) y expone metodos para mostrar cada pantalla en el centro.
 */
public class ScreenController {

    // Logger para registrar eventos de navegacion y facilitar el debug en produccion.
    private static final Logger logger = LoggerFactory.getLogger(ScreenController.class);
    // Referencia al BorderPane principal donde se colocaran las pantallas en el centro.
    private final BorderPane rootPane;
    // Referencia al controlador de autenticacion para pasarla a pantallas de login/registro.
    // No es final para permitir inyeccion posterior mediante el setter cuando el AuthController
    // se cree despues del ScreenController (inyeccion por setter).
    private AuthController authController;
    // Referencia al controlador de traduccion para pasarla cuando se muestre el EditorScreen.
    private final TranslationController translationController;
    // Referencia al cliente Flask para pasarla al EditorScreen y usar servicios locales.
    private final FlaskClient flaskClient;
    // Servicio de autenticacion compartido para la pantalla de ajustes (cambio de contrasena).
    private AuthService authService;
    // Callback que recarga los proveedores de traduccion al guardar la configuracion.
    private Runnable configReloader;

    /**
     * Construye el controlador de pantallas y guarda la referencia al BorderPane principal.
     * @param rootPane el BorderPane que actua como contenedor principal de la UI
     * @param authController el controlador de autenticacion (puede ser null inicialmente)
     */
    public ScreenController(BorderPane rootPane, AuthController authController, TranslationController translationController, FlaskClient flaskClient) {
        // Asignamos la referencia del BorderPane recibido al atributo interno.
        this.rootPane = rootPane;
        // Asignamos la referencia del AuthController recibido (puede ser null inicialmente).
        this.authController = authController;
        // Guardamos el TranslationController recibido para poder crear el EditorScreen con sus dependencias.
        this.translationController = translationController;
        // Guardamos el FlaskClient recibido para pasarlo al EditorScreen cuando sea necesario.
        this.flaskClient = flaskClient;
        // Registramos la creacion del controlador para facilitar rastreo en logs.
        logger.info("ScreenController inicializado con BorderPane principal y AuthController");
    }

    /**
     * Inyecta el AuthController despues de la creacion del ScreenController.
     * Este metodo permite crear primero el ScreenController y luego asignar
     * el AuthController cuando este haya sido inicializado.
     * @param authController instancia de AuthController a inyectar
     */
    public void setAuthController(AuthController authController) {
        // Asignamos el AuthController recibido al atributo interno para que
        // las pantallas de autenticacion puedan usarlo cuando sea necesario.
        this.authController = authController;
        // Registramos la inyeccion en el log para facilitar el debug y auditoria.
        logger.info("AuthController inyectado en ScreenController");
    }

    /**
     * Inyecta el servicio de autenticacion compartido para la pantalla de ajustes.
     * @param authService servicio de autenticacion de la aplicacion
     */
    public void setAuthService(AuthService authService) {
        // Guardamos la referencia para permitir cambiar la contrasena local desde Ajustes
        this.authService = authService;
    }

    /**
     * Devuelve el servicio de autenticacion compartido.
     * @return AuthService inyectado o null en pruebas
     */
    public AuthService getAuthService() {
        // Expuesto para que SettingsScreen y MainScreen consulten la sesion actual
        return authService;
    }

    /**
     * Registra la accion que recarga los proveedores al guardar la configuracion.
     * @param configReloader callback de recarga (puede ser null)
     */
    public void setConfigReloader(Runnable configReloader) {
        // Se invoca despues de persistir los cambios de Ajustes
        this.configReloader = configReloader;
    }

    /**
     * Notifica que la configuracion cambio para aplicar los nuevos proveedores en vivo.
     */
    public void notifyConfigChanged() {
        // Ejecutamos el callback si fue registrado por Main
        if (this.configReloader != null) {
            this.configReloader.run();
        }
    }

    /**
     * Devuelve el cliente Flask compartido.
     * @return FlaskClient de la aplicacion
     */
    public FlaskClient getFlaskClient() {
        // Expuesto para que MainScreen pueda mostrar el estado del servicio local
        return flaskClient;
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
     * Muestra la pantalla de registro (RegisterScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `RegisterScreen` pasando el `authController`.
     */
    public void showRegisterScreen() {
        // Instanciamos la pantalla de registro usando el AuthController almacenado.
        RegisterScreen register = new RegisterScreen(this.authController, this);
        // Colocamos la vista de registro en el area central del BorderPane.
        this.rootPane.setCenter(register);
        // Registramos el evento de navegacion en el logger.
        logger.info("Navegacion: mostrando RegisterScreen");
    }

    /**
     * Muestra la pantalla de verificacion (VerificationScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `VerificationScreen` pasando el `authController` y el email.
     * @param email direccion de correo a verificar
     */
    public void showVerificationScreen(String email) {
        // Instanciamos la pantalla de verificacion con el email proporcionado.
        VerificationScreen verification = new VerificationScreen(this.authController, email);
        // Colocamos la vista de verificacion en el area central del BorderPane.
        this.rootPane.setCenter(verification);
        // Registramos el evento de navegacion en el logger.
        logger.info("Navegacion: mostrando VerificationScreen para " + email);
    }

    /**
     * Muestra la pantalla de login (LoginScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `LoginScreen` pasando el `authController`.
     */
    public void showLoginScreen() {
        // Instanciamos la pantalla de login usando el AuthController almacenado.
        LoginScreen login = new LoginScreen(this.authController, this);
        // Colocamos la vista de login en el area central del BorderPane.
        this.rootPane.setCenter(login);
        // Registramos el evento de navegacion en el logger.
        logger.info("Navegacion: mostrando LoginScreen");
    }

    /**
     * Muestra la pantalla principal (MainScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `MainScreen` y la coloca con `setCenter()`.
     */
    public void showMainScreen() {
        // Instanciamos la pantalla principal para la navegacion principal de la app.
        // Pasamos el controlador actual al constructor para que la pantalla pueda navegar.
        MainScreen main = new MainScreen(this);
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
        // Creamos el EditorScreen pasando este ScreenController, el TranslationController y el FlaskClient.
        EditorScreen editor = new EditorScreen(this, this.translationController, this.flaskClient);
        // Colocamos la vista de edicion en el centro del BorderPane.
        this.rootPane.setCenter(editor);
        // Registramos el cambio para poder rastrear el flujo de usuario.
        logger.info("Navegacion: mostrando EditorScreen");
    }

    /**
     * Reanuda un proyecto guardado abriendolo en el editor.
     * @param projectId identificador del proyecto a cargar desde disco
     */
    public void showEditorScreen(String projectId) {
        // Creamos un editor nuevo y le pedimos que cargue el proyecto en segundo plano
        EditorScreen editor = new EditorScreen(this, this.translationController, this.flaskClient);
        this.rootPane.setCenter(editor);
        editor.loadProjectAsync(projectId);
        logger.info("Navegacion: reanudando proyecto {} en EditorScreen", projectId);
    }

    /**
     * Muestra la pantalla de configuracion (SettingsScreen) en el centro del BorderPane.
     * Crea una nueva instancia de `SettingsScreen` y la coloca con `setCenter()`.
     */
    public void showSettingsScreen() {
        // Abrimos la seccion general por defecto
        showSettingsScreen(SettingsScreen.SECTION_TRANSLATION);
    }

    /**
     * Muestra la pantalla de configuracion abriendo una seccion concreta.
     * @param section identificador de la seccion inicial (translation, local-ai, api-keys, ocr, security)
     */
    public void showSettingsScreen(String section) {
        // Instanciamos la pantalla de ajustes con la seccion solicitada
        SettingsScreen settings = new SettingsScreen(this, this.flaskClient, section);
        // Establecemos la vista de ajustes en el area central del BorderPane.
        this.rootPane.setCenter(settings);
        // Registramos el evento de navegacion en los logs.
        logger.info("Navegacion: mostrando SettingsScreen ({})", section);
    }

    /**
     * Cierra la sesion actual si existe un AuthController y vuelve a la bienvenida.
     */
    public void logout() {
        // Delegamos en AuthController para limpiar la sesion y navegar.
        if (this.authController != null) {
            this.authController.handleLogout();
        } else {
            // Sin AuthController solo navegamos a la pantalla de bienvenida.
            this.showWelcomeScreen();
        }
    }
}
