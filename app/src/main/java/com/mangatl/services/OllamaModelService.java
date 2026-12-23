package com.mangatl.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mangatl.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * OllamaModelService consulta y administra los modelos del servidor local de Ollama.
 * Permite listar los modelos instalados para mostrarlos en la interfaz y descargar
 * modelos recomendados mediante /api/pull sin que el usuario use la terminal.
 */
public class OllamaModelService {

    // Logger para registrar eventos y errores del servicio de modelos
    private static final Logger logger = LoggerFactory.getLogger(OllamaModelService.class);
    // Patron permitido para identificadores de modelo de Ollama
    private static final String MODEL_ID_PATTERN = "^[A-Za-z0-9._:/-]{1,120}$";

    // URL base del servidor Ollama (sin barra final)
    private final String baseUrl;
    // Timeout para consultas cortas como listar modelos
    private final Duration timeout;
    // Cliente HTTP compartido
    private final HttpClient httpClient;
    // Mapper JSON
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Listener de progreso para la descarga de un modelo.
     */
    @FunctionalInterface
    public interface ProgressListener {
        /**
         * Notifica el avance de la descarga.
         * @param status estado informado por Ollama (por ejemplo "pulling manifest")
         * @param completed bytes descargados (0 si no esta disponible)
         * @param total bytes totales (0 si no esta disponible)
         */
        void onProgress(String status, long completed, long total);
    }

    /**
     * Crea el servicio a partir de la configuracion global.
     */
    public OllamaModelService() {
        this(AppConfig.get());
    }

    /**
     * Crea el servicio a partir de AppConfig.
     * @param config configuracion con la URL de Ollama
     */
    public OllamaModelService(AppConfig config) {
        this(config.getOllamaUrl(), Duration.ofSeconds(5));
    }

    /**
     * Crea el servicio con URL y timeout explicitos (util para pruebas).
     * @param baseUrl URL base de Ollama
     * @param timeout timeout de consultas cortas
     */
    public OllamaModelService(String baseUrl, Duration timeout) {
        this.baseUrl = AppConfig.stripTrailingSlash(baseUrl == null ? "" : baseUrl.trim());
        this.timeout = timeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    /**
     * Comprueba si el servidor Ollama responde.
     * @return true si /api/tags responde correctamente
     */
    public boolean isAvailable() {
        try {
            // Si podemos listar modelos el servidor esta activo
            listInstalledModels();
            return true;
        } catch (IOException e) {
            logger.debug("Ollama no disponible en {}: {}", baseUrl, e.getMessage());
            return false;
        }
    }

    /**
     * Lista los nombres de los modelos instalados en Ollama.
     * @return lista de identificadores de modelo
     * @throws IOException si el servidor no responde o la respuesta es invalida
     */
    public List<String> listInstalledModels() throws IOException {
        if (!AppConfig.isValidHttpUrl(baseUrl)) {
            throw new IOException("Ollama URL is not valid: " + baseUrl);
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/tags"))
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IOException("Ollama responded HTTP " + response.statusCode());
            }
            JsonNode root = mapper.readTree(response.body());
            List<String> models = new ArrayList<>();
            JsonNode array = root.path("models");
            if (array.isArray()) {
                for (JsonNode model : array) {
                    String name = model.path("name").asText("");
                    if (!name.isEmpty()) {
                        models.add(name);
                    }
                }
            }
            return models;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while listing Ollama models", e);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("No se pudo consultar los modelos de Ollama: {}", e.getMessage());
            throw new IOException("Could not reach Ollama at " + baseUrl + ": " + e.getMessage(), e);
        }
    }

    /**
     * Descarga un modelo recomendado mediante el endpoint /api/pull de Ollama.
     * El metodo bloquea hasta terminar y reporta el progreso linea por linea.
     * @param model identificador del modelo a descargar
     * @param listener listener de progreso (puede ser null)
     * @throws IOException si Ollama no responde o devuelve un error
     */
    public void pullModel(String model, ProgressListener listener) throws IOException {
        if (!AppConfig.isValidHttpUrl(baseUrl)) {
            throw new IOException("Ollama URL is not valid: " + baseUrl);
        }
        if (model == null || !model.trim().matches(MODEL_ID_PATTERN)) {
            throw new IOException("Invalid model name: " + model);
        }
        String cleanModel = model.trim();
        try {
            // Construimos la peticion de descarga en streaming
            ObjectNode body = mapper.createObjectNode();
            body.put("model", cleanModel);
            body.put("stream", true);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/pull"))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/x-ndjson")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<InputStream> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream stream = response.body();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                if (response.statusCode() != 200) {
                    String detail = reader.lines().findFirst().orElse("");
                    throw new IOException("Ollama responded HTTP " + response.statusCode()
                            + (detail.isEmpty() ? "" : ": " + detail));
                }
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.trim().isEmpty()) {
                        continue;
                    }
                    JsonNode node = mapper.readTree(line);
                    // Si Ollama reporta un error lo propagamos como fallo de descarga
                    String error = node.path("error").asText("");
                    if (!error.isEmpty()) {
                        throw new IOException("Ollama error: " + error);
                    }
                    String status = node.path("status").asText("");
                    long completed = node.path("completed").asLong(0L);
                    long total = node.path("total").asLong(0L);
                    if (listener != null) {
                        listener.onProgress(status, completed, total);
                    }
                }
            }
            logger.info("Modelo de Ollama descargado: {}", cleanModel);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while downloading model " + cleanModel, e);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("No se pudo descargar el modelo {}: {}", cleanModel, e.getMessage());
            throw new IOException("Could not download model " + cleanModel + ": " + e.getMessage(), e);
        }
    }
}
