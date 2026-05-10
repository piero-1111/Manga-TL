package com.mangatl.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * FlaskServerManager se encarga de iniciar y detener el microservidor Flask como un subproceso del sistema operativo.
 * Gestiona el ciclo de vida del servidor Flask, incluyendo su arranque, verificación de salud y apagado.
 */
public class FlaskServerManager {

    // Logger para registrar eventos y errores de la clase FlaskServerManager.
    private static final Logger logger = LoggerFactory.getLogger(FlaskServerManager.class);
    // El proceso del microservidor Flask en ejecución.
    private Process process;
    // La ruta absoluta al script principal de Flask (app.py).
    private final String flaskScriptPath;
    // Cliente para verificar la salud del microservidor Flask.
    private final FlaskClient flaskClient;

    /**
     * Constructor de FlaskServerManager.
     * @param flaskScriptPath la ruta absoluta al archivo app.py del microservidor Flask.
     */
    public FlaskServerManager(String flaskScriptPath) {
        // Guardamos la ruta del script de Flask.
        this.flaskScriptPath = flaskScriptPath;
        // Creamos una instancia de FlaskClient para poder verificar la salud del servidor.
        this.flaskClient = new FlaskClient();
    }

    /**
     * Inicia el microservidor Flask como un subproceso.
     * Espera hasta 10 segundos para que el servidor responda a las verificaciones de salud.
     * @return true si el servidor se inició correctamente y está disponible, false en caso contrario.
     */
    public boolean start() {
        // Registramos la intención de iniciar el microservidor Flask.
        logger.info("Intentando iniciar el microservidor Flask desde: {}", flaskScriptPath);
        try {
            // Creamos un ProcessBuilder para ejecutar el comando de Python.
            // El comando es "python" seguido de la ruta al script de Flask.
            ProcessBuilder builder = new ProcessBuilder("C:\\Users\\piero\\Desktop\\Manga-TL\\flask\\venv\\Scripts\\python.exe", flaskScriptPath);
            // Redirigimos la salida de error del subproceso a la salida estándar para ver los logs de Flask.
            builder.redirectErrorStream(true);
            // Iniciamos el proceso de Flask.
            process = builder.start();
            // Registramos que el proceso de Flask ha sido iniciado.
            logger.info("Proceso Flask iniciado. Esperando que el servidor esté disponible...");

            // Intentamos verificar la salud del servidor durante un máximo de 10 segundos.
            for (int i = 0; i < 10; i++) {
                // Esperamos un segundo antes de cada verificación.
                TimeUnit.SECONDS.sleep(1);
                // Verificamos si el servidor Flask está en línea.
                if (flaskClient.checkHealth()) {
                    // Si el servidor responde, registramos el éxito y devolvemos true.
                    logger.info("Microservidor Flask disponible y funcionando.");
                    return true;
                }
            }
            // Si el servidor no responde después de 10 segundos, registramos una advertencia.
            logger.warn("Microservidor Flask no respondió a tiempo.");
            // Destruimos el proceso si no pudo arrancar correctamente.
            process.destroy();
            return false;
        } catch (IOException e) {
            // Capturamos errores relacionados con la ejecución del proceso.
            logger.error("Error de I/O al iniciar el microservidor Flask: {}", e.getMessage(), e);
            return false;
        } catch (InterruptedException e) {
            // Capturamos interrupciones mientras esperamos.
            logger.error("El hilo fue interrumpido mientras esperaba que Flask iniciara: {}", e.getMessage(), e);
            // Restauramos el estado de interrupción.
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            // Capturamos cualquier otra excepción inesperada.
            logger.error("Error inesperado al iniciar el microservidor Flask: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * Detiene el microservidor Flask si está en ejecución.
     * Destruye el proceso asociado al servidor Flask.
     */
    public void stop() {
        // Verificamos si el proceso de Flask existe y está en ejecución.
        if (process != null) {
            // Registramos la intención de detener el microservidor Flask.
            logger.info("Deteniendo el microservidor Flask.");
            // Destruimos el proceso de Flask.
            process.destroy();
            // Registramos que el microservidor Flask ha sido detenido.
            logger.info("Microservidor Flask detenido.");
        } else {
            // Si no hay un proceso en ejecución, registramos que no hay nada que detener.
            logger.info("No hay microservidor Flask en ejecución para detener.");
        }
    }
}

