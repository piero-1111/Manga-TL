package com.mangatl;

import com.mangatl.config.AppConfig;
import com.mangatl.controllers.AuthController;
import com.mangatl.controllers.ScreenController;
import com.mangatl.controllers.TranslationController;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.AuthService;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.FlaskServerManager;
import com.mangatl.services.InpaintingService;
import com.mangatl.services.OcrProviderFactory;
import com.mangatl.services.TranslationProviderFactory;
import com.mangatl.ui.Theme;
import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Main - Punto de entrada a MangaTL.
 * Esta clase arranca JavaFX, inicia el microservidor Flask local, construye
 * los providers del pipeline y muestra la ventana principal.
 */
public class Main extends Application {

    // Logger para registrar eventos del ciclo de vida de la app
    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    // Controlador de pantallas que gestiona la navegacion entre vistas
    private ScreenController screenController;
    // Gestor del microservidor Flask, para iniciarlo y detenerlo como subproceso
    private FlaskServerManager flaskServerManager;
    // Cliente HTTP compartido con el microservidor Flask local
    private FlaskClient flaskClient;

    /**
     * Metodo de entrada de Java - lo primero que ejecuta la JVM.
     * @param args argumentos de linea de comandos pasados a JavaFX
     */
    public static void main(String[] args) {
        // launch() arranca JavaFX e invoca init() y start()
        launch(args);
    }

    /**
     * Se ejecuta antes de mostrar cualquier ventana: arranca el microservidor Flask.
     * @throws Exception si algo falla durante la inicializacion
     */
    @Override
    public void init() throws Exception {
        // Registramos el inicio para poder rastrear problemas en produccion
        logger.info("Iniciando MangaTL...");
        // Cargamos la configuracion de la aplicacion (sin rutas hardcodeadas)
        AppConfig config = AppConfig.get();
        this.flaskClient = new FlaskClient(config);

        // Resolvemos la ruta del script Flask desde el proyecto o la configuracion
        String flaskScriptPath = config.getFlaskScriptPath();
        if (flaskScriptPath == null) {
            // Sin script no podemos lanzar el microservidor; seguimos con advertencia
            logger.warn("No se encontro flask/app.py; las funciones de OCR no estaran disponibles");
            return;
        }
        Path scriptPath = Paths.get(flaskScriptPath);
        this.flaskServerManager = new FlaskServerManager(config, this.flaskClient, scriptPath);

        // Intentamos iniciar el microservidor Flask
        if (flaskServerManager.start()) {
            logger.info("Microservidor Flask iniciado correctamente en {}", this.flaskClient.getBaseUrl());
        } else {
            logger.warn("Microservidor Flask no disponible - funciones de OCR desactivadas");
        }
    }

    /**
     * Start() - construye las dependencias y muestra la ventana principal.
     * @param stage ventana principal creada por JavaFX
     * @throws Exception si la ventana no puede construirse
     */
    @Override
    public void start(Stage stage) throws Exception {
        // Creamos un BorderPane raiz como contenedor principal de la Scene
        BorderPane root = new BorderPane();
        // Cargamos la configuracion global
        AppConfig config = AppConfig.get();

        // Creamos el servicio de autenticacion que gestiona login/registro y tokens
        AuthService authService = new AuthService();
        // Reutilizamos el cliente creado en init() o creamos uno nuevo si no existe
        if (this.flaskClient == null) {
            this.flaskClient = new FlaskClient(config);
        }
        FlaskClient flaskClient = this.flaskClient;

        // Creamos los providers de OCR segun la configuracion (Flask, Google o Azure)
        OcrProvider japaneseOcrProvider = OcrProviderFactory.create(config, flaskClient, "ja");
        OcrProvider koreanOcrProvider = OcrProviderFactory.create(config, flaskClient, "ko");
        // Seleccionamos el provider de traduccion segun la configuracion
        TranslationProvider translationProvider = TranslationProviderFactory.create(config);
        // Creamos el servicio de inpainting (Flask con respaldo local)
        InpaintingService inpaintingService = new InpaintingService(flaskClient, config);

        // Creamos el TranslationController que orquesta OCR -> inpainting -> traduccion
        TranslationController translationController = new TranslationController(
                japaneseOcrProvider, koreanOcrProvider, translationProvider, flaskClient, inpaintingService);

        // Instanciamos el ScreenController con la raiz y las dependencias necesarias
        ScreenController controller = new ScreenController(root, null, translationController, flaskClient);
        // Compartimos el servicio de autenticacion para cambiar la contrasena desde Ajustes
        controller.setAuthService(authService);
        // Al guardar Ajustes recargamos OCR, traduccion e inpainting sin reiniciar la app
        controller.setConfigReloader(() -> reloadProviders(config, flaskClient, translationController));
        // Creamos el AuthController y lo inyectamos en el ScreenController
        AuthController authController = new AuthController(authService, controller);
        controller.setAuthController(authController);
        // Guardamos el controlador para uso posterior
        this.screenController = controller;
        // Mostramos la pantalla de bienvenida
        controller.showWelcomeScreen();

        // Ajustamos el tamano inicial al area visible real de la pantalla (evita ventanas mas grandes)
        Rectangle2D visualBounds = Screen.getPrimary().getVisualBounds();
        double initialWidth = Math.min(1400, visualBounds.getWidth() * 0.92);
        double initialHeight = Math.min(860, visualBounds.getHeight() * 0.88);
        double minimumWidth = Math.min(860, visualBounds.getWidth());
        double minimumHeight = Math.min(480, visualBounds.getHeight());

        // La Scene es el contenido dentro del Stage; usamos la raiz BorderPane
        Scene scene = new Scene(root, initialWidth, initialHeight);
        // Aplicamos la identidad visual global (tema oscuro) a todas las pantallas
        Theme.apply(scene);
        // Titulo que aparece en la barra superior de la ventana
        stage.setTitle("MangaTL - Translation Studio");
        // Tamano minimo comodo pero que sigue cabiendo en pantallas pequenas
        stage.setMinWidth(minimumWidth);
        stage.setMinHeight(minimumHeight);
        // Asignamos la scene al stage y mostramos la ventana centrada
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
        logger.info("Ventana principal iniciada correctamente");
    }

    /**
     * Reconstruye los proveedores del pipeline con la configuracion actual.
     * @param config configuracion ya guardada
     * @param flaskClient cliente Flask compartido
     * @param translationController controlador de traduccion a actualizar
     */
    private void reloadProviders(AppConfig config, FlaskClient flaskClient,
                                 TranslationController translationController) {
        // Reconstruimos OCR para japones y coreano segun el proveedor elegido
        OcrProvider japaneseOcr = OcrProviderFactory.create(config, flaskClient, "ja");
        OcrProvider koreanOcr = OcrProviderFactory.create(config, flaskClient, "ko");
        // Reconstruimos el proveedor de traduccion (Ollama, DeepL o Google)
        TranslationProvider translation = TranslationProviderFactory.create(config);
        // Reconstruimos el inpainting para aplicar las banderas actuales
        InpaintingService inpainting = new InpaintingService(flaskClient, config);
        // Aplicamos los nuevos proveedores al controlador en ejecucion
        translationController.updateProviders(japaneseOcr, koreanOcr, translation, inpainting);
        logger.info("Configuracion aplicada en vivo (OCR={}, traduccion={})",
                config.getOcrProviderName(), config.getTranslationProviderName());
    }

    /**
     * Stop() - se ejecuta cuando el usuario cierra la ventana.
     * Detiene el microservidor Flask y libera recursos.
     * @throws Exception si algo falla al cerrar
     */
    @Override
    public void stop() throws Exception {
        // Si el FlaskServerManager existe, detenemos el microservidor Flask
        if (flaskServerManager != null) {
            flaskServerManager.stop();
        }
        // Registramos el cierre limpio de la app
        logger.info("Cerrando Manga-TL...");
    }
}
