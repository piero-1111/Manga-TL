package com.mangatl.services;

import com.mangatl.testsupport.StubHttpServer;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de OllamaModelService contra un servidor HTTP local simulado.
 */
class OllamaModelServiceTest {

    @Test
    void listInstalledModelsParsesTagsResponse() throws Exception {
        // El stub responde como /api/tags de Ollama
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"models\":[{\"name\":\"qwen2.5:7b\"},{\"name\":\"gemma2:2b\"}]}";
            OllamaModelService service = new OllamaModelService(server.baseUrl(), Duration.ofSeconds(2));
            List<String> models = service.listInstalledModels();
            assertEquals(List.of("qwen2.5:7b", "gemma2:2b"), models);
            assertEquals("/api/tags", server.lastPath);
            assertEquals("GET", server.lastMethod);
            assertTrue(service.isAvailable());
        }
    }

    @Test
    void listInstalledModelsHandlesErrorsAndInvalidUrl() throws Exception {
        // Codigo HTTP distinto de 200 se reporta como IOException
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 500;
            server.responseBody = "{\"error\":\"fallo\"}";
            OllamaModelService service = new OllamaModelService(server.baseUrl(), Duration.ofSeconds(2));
            assertThrows(java.io.IOException.class, service::listInstalledModels);
            assertFalse(service.isAvailable());
        }
        // URL no HTTP se rechaza sin llamar a la red
        OllamaModelService invalid = new OllamaModelService("file:///tmp/ollama", Duration.ofSeconds(1));
        assertThrows(java.io.IOException.class, invalid::listInstalledModels);
    }

    @Test
    void pullModelStreamsProgressLines() throws Exception {
        // Simulamos la salida NDJSON de /api/pull con progreso y exito final
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"status\":\"pulling manifest\"}\n"
                    + "{\"status\":\"downloading\",\"total\":1000,\"completed\":250}\n"
                    + "{\"status\":\"success\"}\n";
            OllamaModelService service = new OllamaModelService(server.baseUrl(), Duration.ofSeconds(2));
            List<String> statuses = new ArrayList<>();
            List<Long> completedValues = new ArrayList<>();
            service.pullModel("qwen2.5:7b", (status, completed, total) -> {
                statuses.add(status);
                completedValues.add(completed);
            });
            assertEquals("/api/pull", server.lastPath);
            assertEquals("POST", server.lastMethod);
            assertTrue(server.lastBody.contains("\"model\":\"qwen2.5:7b\""));
            assertTrue(server.lastBody.contains("\"stream\":true"));
            assertEquals(List.of("pulling manifest", "downloading", "success"), statuses);
            assertEquals(0L, completedValues.get(0));
            assertEquals(250L, completedValues.get(1));
        }
    }

    @Test
    void pullModelReportsServerErrorsAndValidatesModelName() throws Exception {
        // Un campo error en el streaming debe propagarse como IOException
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseBody = "{\"error\":\"model not found\"}\n";
            OllamaModelService service = new OllamaModelService(server.baseUrl(), Duration.ofSeconds(2));
            java.io.IOException error = assertThrows(java.io.IOException.class,
                    () -> service.pullModel("modelo-malo", null));
            assertTrue(error.getMessage().contains("model not found"));
            // Nombres con caracteres no permitidos se rechazan antes de la peticion
            assertThrows(java.io.IOException.class, () -> service.pullModel("modelo con espacios", null));
        }
        // HTTP 404 se reporta con el codigo
        try (StubHttpServer server = new StubHttpServer()) {
            server.responseStatus = 404;
            server.responseBody = "{\"error\":\"not found\"}";
            OllamaModelService service = new OllamaModelService(server.baseUrl(), Duration.ofSeconds(2));
            assertThrows(java.io.IOException.class, () -> service.pullModel("qwen2.5:7b", null));
        }
    }

    @Test
    void pullModelRejectsInvalidBaseUrl() {
        // Una URL invalida no debe iniciar ninguna descarga
        OllamaModelService service = new OllamaModelService("not-a-url", Duration.ofSeconds(1));
        assertThrows(java.io.IOException.class, () -> service.pullModel("qwen2.5:7b", null));
        assertFalse(Files.exists(Path.of("not-a-url")));
    }
}
