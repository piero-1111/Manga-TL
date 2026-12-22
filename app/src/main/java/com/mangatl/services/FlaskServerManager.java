package com.mangatl.services;

import com.mangatl.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

/**
 * FlaskServerManager se encarga de iniciar, supervisar y detener el
 * microservidor Flask como subproceso del sistema operativo.
 * Reutiliza un servidor ya activo y evita dejar procesos huerfanos.
 */
public class FlaskServerManager {

    // Logger para registrar eventos y errores del ciclo de vida de Flask
    private static final Logger logger = LoggerFactory.getLogger(FlaskServerManager.class);
    // Proceso del microservidor Flask en ejecucion
    private volatile Process process;
    // Configuracion de la aplicacion
    private final AppConfig config;
    // Cliente para verificar la salud y comunicarse con Flask
    private final FlaskClient flaskClient;
    // Ruta absoluta al script app.py de Flask
    private final Path flaskScriptPath;

    /**
     * Constructor de compatibilidad que recibe solo la ruta del script.
     * @param flaskScriptPath ruta absoluta al archivo app.py
     */
    public FlaskServerManager(String flaskScriptPath) {
        // Usamos la configuracion global y un cliente por defecto
        this(AppConfig.get(), new FlaskClient(AppConfig.get()), flaskScriptPath != null ? Paths.get(flaskScriptPath) : null);
    }

    /**
     * Constructor principal con dependencias inyectables.
     * @param config configuracion de la aplicacion
     * @param flaskClient cliente HTTP para verificar la salud
     * @param flaskScriptPath ruta al script app.py
     */
    public FlaskServerManager(AppConfig config, FlaskClient flaskClient, Path flaskScriptPath) {
        // Guardamos las dependencias recibidas
        this.config = config;
        this.flaskClient = flaskClient;
        this.flaskScriptPath = flaskScriptPath;
    }

    /**
     * Inicia el microservidor Flask si no esta ya en ejecucion.
     * Espera hasta el timeout configurado para que /health responda.
     * @return true si el servidor quedo disponible, false en caso contrario
     */
    public boolean start() {
        // Si el servidor ya responde, no lanzamos un segundo proceso
        if (flaskClient.checkHealth()) {
            logger.info("Microservidor Flask ya estaba en ejecucion en {}", flaskClient.getBaseUrl());
            return true;
        }
        // Validamos que el script exista antes de lanzar el proceso
        if (flaskScriptPath == null || !Files.isRegularFile(flaskScriptPath)) {
            logger.error("No se encontro el script de Flask: {}", flaskScriptPath);
            return false;
        }
        try {
            // Resolvemos el interprete Python configurado (venv del proyecto o PATH)
            String pythonCommand = config.getFlaskPythonCommand();
            logger.info("Intentando iniciar el microservidor Flask con: {} {}", pythonCommand, flaskScriptPath);
            // Construimos el proceso con el directorio flask/ como directorio de trabajo
            ProcessBuilder builder = new ProcessBuilder(pythonCommand, flaskScriptPath.toString());
            builder.directory(flaskScriptPath.getParent() != null ? flaskScriptPath.getParent().toFile() : null);
            builder.redirectErrorStream(true);
            // Heredamos el puerto configurado por si el usuario lo cambio
            builder.environment().put("MANGATL_FLASK_PORT", String.valueOf(config.getFlaskPort()));
            // Iniciamos el proceso de Flask
            process = builder.start();
            // Volcamos la salida del proceso a los logs en un hilo demonio
            startLogPump(process);

            // Esperamos hasta el timeout configurado a que /health responda
            int timeoutSeconds = Math.max(1, config.getFlaskStartupTimeoutSeconds());
            long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
            while (System.currentTimeMillis() < deadline) {
                // Si el proceso murio no tiene sentido seguir esperando
                if (!process.isAlive()) {
                    logger.error("El proceso Flask termino inesperadamente con codigo {}", process.exitValue());
                    return false;
                }
                // Verificamos la salud del servidor
                if (flaskClient.checkHealth()) {
                    logger.info("Microservidor Flask disponible y funcionando");
                    return true;
                }
                // Esperamos un poco antes del siguiente intento
                TimeUnit.MILLISECONDS.sleep(500);
            }
            // Si se agoto el tiempo, detenemos el proceso para no dejarlo huerfano
            logger.warn("El microservidor Flask no respondio en {} segundos", timeoutSeconds);
            stop();
            return false;
        } catch (IOException e) {
            // Error al lanzar el proceso Python
            logger.error("Error de I/O al iniciar el microservidor Flask: {}", e.getMessage(), e);
            return false;
        } catch (InterruptedException e) {
            // Interrupcion mientras esperabamos la salud del servidor
            Thread.currentThread().interrupt();
            logger.error("El hilo fue interrumpido mientras esperaba que Flask iniciara: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * Lanza un hilo demonio que lee la salida del proceso y la registra en el log.
     * Evita que el buffer del pipe se llene y bloquee al proceso Flask.
     * @param targetProcess proceso del cual leer la salida
     */
    private void startLogPump(Process targetProcess) {
        // Creamos un hilo ligero que no impide cerrar la JVM
        Thread pump = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(targetProcess.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                // Leemos linea a linea hasta que el proceso cierre su salida
                while ((line = reader.readLine()) != null) {
                    logger.info("[flask] {}", line);
                }
            } catch (IOException e) {
                // Si el proceso se cierra, la lectura puede fallar; solo lo registramos
                logger.debug("Fin de la lectura de salida de Flask: {}", e.getMessage());
            }
        }, "flask-log-pump");
        // Marcamos el hilo como demonio para no bloquear el cierre de la app
        pump.setDaemon(true);
        pump.start();
    }

    /**
     * Detiene el microservidor Flask si esta en ejecucion.
     * Intenta un cierre ordenado y luego fuerza la terminacion.
     */
    public void stop() {
        // Tomamos una referencia local del proceso para evitar condiciones de carrera
        Process current = process;
        if (current == null || !current.isAlive()) {
            logger.info("No hay microservidor Flask en ejecucion para detener");
            process = null;
            return;
        }
        logger.info("Deteniendo el microservidor Flask");
        // Solicitamos el cierre ordenado
        current.destroy();
        try {
            // Esperamos hasta 5 segundos a que termine
            if (!current.waitFor(5, TimeUnit.SECONDS)) {
                // Si sigue vivo, forzamos su terminacion
                logger.warn("Flask no termino a tiempo; forzando cierre");
                current.destroyForcibly();
            }
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y forzamos el cierre
            Thread.currentThread().interrupt();
            current.destroyForcibly();
        }
        process = null;
        logger.info("Microservidor Flask detenido");
    }

    /**
     * Indica si el proceso Flask gestionado esta vivo.
     * @return true si el proceso existe y sigue en ejecucion
     */
    public boolean isRunning() {
        // Leemos la referencia volatil y consultamos al proceso
        Process current = process;
        return current != null && current.isAlive();
    }
}
