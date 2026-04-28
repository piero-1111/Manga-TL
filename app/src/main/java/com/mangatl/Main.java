package com.mangatl;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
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
        //Por ahora usamos un StackPane vacío como contenido temporal
        //en el paso 2 lo remplazamos con la WelcomeScreen real
        StackPane contenedorTemporal = new StackPane();

        //La Scene es el contenido dentro del Stage
        //el Stage es la ventana, la Scene es lo que se ve dentro
        //900x600 es el tamaño inicial de la ventana
        Scene scene = new Scene(contenedorTemporal, 900, 600);
        //Titulo que aparece en la barra superior de la ventana
        stage.setTitle("Manga-TL");
        //Tamaño mínimo para que el usuario no pueda achicar
        //la ventana hasta romper el layout
        stage.setMaxWidth(800);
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
        //Registramos el cierre limpio de la app
        logger.info("Cerrando Manga-TL...");
    }
}
