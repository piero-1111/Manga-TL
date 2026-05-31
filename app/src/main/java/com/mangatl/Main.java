package com.mangatl;

import com.mangatl.controllers.AuthController;
import com.mangatl.controllers.ScreenController;
import com.mangatl.controllers.TranslationController; // Importamos TranslationController para orquestar OCR+traducción
import com.mangatl.providers.ocr.MangaOcrProvider; // Importamos MangaOcrProvider que usará FlaskClient
import com.mangatl.providers.translation.OllamaProvider; // Importamos OllamaProvider (stub de traducción)
import com.mangatl.services.AuthService;
import com.mangatl.services.FlaskClient; // Importamos FlaskClient para interactuar con el microservidor Flask
import com.mangatl.services.FlaskServerManager; // Importamos FlaskServerManager para gestionar el ciclo de vida del servidor Flask
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main - Punto de entrada a MangaTL.
 * Esta clase arranca JavaFX y configura la ventana principal
 * Por ahora solo muestra una ventana vacía - las pantallas reales
 * se construyen en el paso 2 (UI esqueleto).
 * Extiende Application porque JavaFX requiere esto para iniciar la aplicación gráfica.
 */

public class Main extends Application {
    //Logger para registrar eventos del ciclo de vida de la app-
    //usamos SLF4J como interfaz para no depender de logback directamente
    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    // Controlador de pantallas que gestionara la navegacion entre vistas.
    // Se guarda como atributo de la clase para poder usarlo desde otros
    // metodos de la aplicacion en el futuro.
    private ScreenController screenController;
    // Cliente para comunicarse con el microservidor Flask local.
    // Gestor del microservidor Flask, para iniciarlo y detenerlo como subproceso.
    private FlaskServerManager flaskServerManager;

    /**
     * Método de entrada de Java - lo primero que ejecuta la JVM
     * su única responsabilidad es transferir el control a JavaFX
     * a traves de launch(), que internamente llama a init() y start().
     * -@param args argumentos de línea de comandos - los pasamos
     *             a JavaFX por si necesita alguno en el futuro.
     */
    public static void main(String[] args) {
        //launch() es el método de Application que arranca todo el
        //sistema de JavaFX - sin esto la UI nunca se inicializa
        launch(args);
    }
    /**
     * "Init ()" - Se ejecuta antes de mostrar cualquoer ventana.
     * Acá irá la inicialización de configuración, verificación
     * de token offline y arranque del microservidor Flask.
     * Por ahora solo registra que la app está iniciando.
     * "@throws" "Exception" si algo falla durante la inicialización
     * JavaFX cerrará la app limpiamente si esto ocurre
     */
    @Override
    public void init() throws Exception{
        //Registramos el inicio para poder rastrear problemas
        //en producción revisando los logs del usuario
        logger.info("Iniciando MangaTL...");

        // Definimos la ruta absoluta al script app.py del microservidor Flask.
        // TODO: Asegúrate de que esta ruta sea correcta para tu entorno.
        String flaskScriptPath = "C:\\Users\\piero\\Desktop\\Manga-TL\\flask\\app.py";
        // Creamos una instancia de FlaskServerManager para gestionar el microservidor Flask.
        this.flaskServerManager = new FlaskServerManager(flaskScriptPath);

        // Intentamos iniciar el microservidor Flask.
        if (flaskServerManager.start()) {
            // Si el microservidor se inicia correctamente, lo registramos.
            logger.info("Microservidor Flask iniciado correctamente");
        } else {
            // Si el microservidor no se inicia, registramos una advertencia.
            logger.warn("Microservidor Flask no disponible - funciones de OCR desactivadas");
        }

    }
    /**
     * Start() - construye y muestra la ventana principal.
     * JavaFX llama a este método automaticamente despues de Init().
     * El Stage que recibe es la ventana principal ya creada por JavaFX.
     * -@param stage es la ventana principal - JavaFX la crea y nos las pasa
     * -@throws Exception si la ventana no puede construirse
     */
    @Override
    public void start(Stage stage) throws Exception {
        // Creamos un BorderPane raiz y lo usamos como contenedor principal de la Scene.
        BorderPane root = new BorderPane();
        // Creamos el servicio de autenticacion que gestionara login/registro y tokens.
        AuthService authService = new AuthService();
        // Antes de crear el ScreenController, inicializamos las dependencias del pipeline de OCR y traducción.
        // Creamos un cliente Flask para comunicarnos con el microservidor local.
        FlaskClient flaskClient = new FlaskClient();
        // Creamos el provider de OCR que usará FlaskClient para llamar a /ocr/japanese.
        MangaOcrProvider mangaOcrProvider = new MangaOcrProvider(flaskClient);
        // Creamos el provider de traducción (stub Ollama por ahora).
        OllamaProvider ollamaProvider = new OllamaProvider();
        // Creamos el TranslationController que orquestará OCR + traducción.
        TranslationController translationController = new TranslationController(mangaOcrProvider, ollamaProvider, flaskClient);
        // Instanciamos el ScreenController pasando la raiz y las dependencias necesarias (AuthController a null por ahora).
        ScreenController controller = new ScreenController(root, null, translationController, flaskClient);
        // Creamos el AuthController pasando el AuthService y el ScreenController para
        // que pueda manejar flujos de autenticacion y navegar entre pantallas.
        AuthController authController = new AuthController(authService, controller);
        // Inyectamos el AuthController en el ScreenController mediante el setter para
        // completar la referencia circular sin romper el orden de inicializacion.
        controller.setAuthController(authController);
        // Guardamos el controlador en el atributo de la clase para su uso posterior.
        this.screenController = controller;
        // Mostramos la pantalla de bienvenida usando el ScreenController para centralizar la navegacion.
        controller.showWelcomeScreen();
        // La Scene es el contenido dentro del Stage; usamos la raiz BorderPane creada arriba.
        // 900x600 es el tamaño inicial de la ventana
        Scene scene = new Scene(root, 900, 600);
        //Titulo que aparece en la barra superior de la ventana
        stage.setTitle("Manga-TL");
        //Tamaño mínimo para que el usuario no pueda achicar
        //la ventana hasta romper el layout
        stage.setMinWidth(800);
        stage.setMinHeight(550);

        //Asignamos la scene al stage - sin esto la ventana está vacía
        stage.setScene(scene);
        //Hacemos visible la ventana - hasta el momento
        //todo se construye en memoria sin mostrarse al usuario
        stage.show();
        logger.info("Ventana principal iniciada correctamente");
    }

    /**
     * -stop() - Se ejecuta cuando el usuario cierra la ventana.
     * Acá irá el código para cerrar el microservidor Flask
     * y liberar recursos antes de que la app termine.
     * -@throws Exception si algo falla al cerrar
     */
    @Override
    public void stop() throws Exception {
        // Si el FlaskServerManager existe, detenemos el microservidor Flask.
        if (flaskServerManager != null) {
            flaskServerManager.stop();
        }
        //Registramos el cierre limpio de la app
        logger.info("Cerrando Manga-TL...");
    }
}
