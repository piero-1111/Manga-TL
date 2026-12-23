package com.mangatl.services;

import com.mangatl.config.AppConfig;
import com.mangatl.testsupport.StubHttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de FlaskServerManager: reutilizacion de servidor activo y validaciones.
 */
class FlaskServerManagerTest {

    @Test
    void startReturnsTrueWhenServerAlreadyHealthy() throws Exception {
        // Si /health ya responde, no se lanza ningun proceso nuevo
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"status\":\"ok\"}";
            FlaskClient client = new FlaskClient(server.baseUrl(), java.time.Duration.ofSeconds(2), java.time.Duration.ofSeconds(2));
            FlaskServerManager manager = new FlaskServerManager(new AppConfig(new Properties()), client, Path.of("no-existe.py"));
            assertTrue(manager.start());
            assertFalse(manager.isRunning());
            manager.stop();
        }
    }

    @Test
    void startReturnsFalseWhenScriptMissing() throws Exception {
        // Sin script valido no se puede iniciar el microservidor
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 503;
            FlaskClient client = new FlaskClient(server.baseUrl(), java.time.Duration.ofSeconds(1), java.time.Duration.ofSeconds(1));
            FlaskServerManager manager = new FlaskServerManager(new AppConfig(new Properties()), client, Path.of("no-existe.py"));
            assertFalse(manager.start());
            manager.stop();
        }
    }

    @Test
    void stopWithoutProcessDoesNothing(@TempDir Path tempDir) {
        // Detener un manager sin proceso no debe fallar
        FlaskServerManager manager = new FlaskServerManager(tempDir.resolve("app.py").toString());
        manager.stop();
        assertFalse(manager.isRunning());
    }
}
