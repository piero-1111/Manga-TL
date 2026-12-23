package com.mangatl.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mangatl.config.AppConfig;
import com.mangatl.models.Bubble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * FlaskClient se encarga de la comunicacion con el microservidor Flask local.
 * Construye los cuerpos JSON con Jackson, aplica timeouts y registra cada fallo.
 * Abstrae los endpoints de OCR, inpainting y salud del microservidor.
 */
public class FlaskClient {

    // Logger para registrar eventos y errores de la clase FlaskClient
    private static final Logger logger = LoggerFactory.getLogger(FlaskClient.class);
    // URL base del microservidor Flask (configurable para pruebas)
    private final String baseUrl;
    // Cliente HTTP nativo de Java 11+ para realizar las solicitudes
    private final HttpClient httpClient;
    // Timeout aplicado a cada peticion individual
    private final Duration requestTimeout;
    // Mapper JSON reutilizable
    private final ObjectMapper mapper = new ObjectMapper();
    // Ultimo error detallado de una peticion (util para mensajes en la UI)
    private volatile String lastError = null;

    /**
     * Constructor por defecto: usa la configuracion global de la aplicacion.
     */
    public FlaskClient() {
        // Delegamos en el constructor que lee AppConfig
        this(AppConfig.get());
    }

    /**
     * Construye un cliente usando la configuracion de la aplicacion.
     * @param config configuracion con host, puerto y timeouts
     */
    public FlaskClient(AppConfig config) {
        // Leemos la configuracion del microservidor
        this(config.getFlaskBaseUrl(), Duration.ofSeconds(10), Duration.ofSeconds(config.getHttpTimeoutSeconds()));
    }

    /**
     * Construye un cliente con parametros explicitos (util para pruebas).
     * @param baseUrl URL base del microservidor sin barra final
     * @param connectTimeout timeout de conexion
     * @param requestTimeout timeout por peticion
     */
    public FlaskClient(String baseUrl, Duration connectTimeout, Duration requestTimeout) {
        // Guardamos la URL normalizada y los timeouts
        this.baseUrl = AppConfig.stripTrailingSlash(baseUrl);
        this.requestTimeout = requestTimeout;
        // Creamos el HttpClient nativo de Java con timeout de conexion
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
    }

    /**
     * Devuelve la URL base configurada del microservidor.
     * @return URL base sin barra final
     */
    public String getBaseUrl() {
        // Util para logs y diagnostico
        return baseUrl;
    }

    /**
     * Devuelve la descripcion del ultimo error registrado por una peticion.
     * @return mensaje de error o null si la ultima peticion fue exitosa
     */
    public String getLastError() {
        // Se usa para incluir el motivo real del fallo de Flask en las excepciones
        return lastError;
    }

    /**
     * Verifica la salud del microservidor Flask mediante GET /health.
     * @return true si el servidor responde 200 OK, false en caso contrario
     */
    public boolean checkHealth() {
        // Registramos la intencion de verificar la salud del servidor
        logger.debug("Verificando la salud del microservidor Flask en {}/health", baseUrl);
        try {
            // Construimos la solicitud GET con timeout corto
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/health"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            // Enviamos la solicitud y obtenemos la respuesta
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                // Registramos que la verificacion fue exitosa
                logger.debug("Microservidor Flask en linea. Estado: {}", response.statusCode());
                return true;
            }
            // Registramos el codigo inesperado
            logger.warn("Microservidor Flask no responde correctamente. Estado: {}", response.statusCode());
            return false;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y devolvemos false
            Thread.currentThread().interrupt();
            logger.error("Verificacion de salud interrumpida: {}", e.getMessage());
            return false;
        } catch (Exception e) {
            // Cualquier fallo de conexion implica que el servidor no esta disponible
            logger.debug("Microservidor Flask no disponible: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Realiza OCR japones enviando la imagen base64 a /ocr/japanese.
     * @param imageBase64 imagen codificada en Base64
     * @return respuesta JSON cruda del servidor o null si ocurre un error
     */
    public String performJapaneseOcr(String imageBase64) {
        // Registramos la intencion de realizar OCR japones
        logger.info("Realizando OCR japones en el microservidor Flask");
        // Construimos el cuerpo JSON {"image": "..."}
        ObjectNode body = mapper.createObjectNode();
        body.put("image", imageBase64);
        return sendPostJson("/ocr/japanese", body);
    }

    /**
     * Realiza OCR coreano enviando la imagen base64 a /ocr/korean.
     * @param imageBase64 imagen codificada en Base64
     * @return respuesta JSON cruda del servidor o null si ocurre un error
     */
    public String performKoreanOcr(String imageBase64) {
        // Registramos la intencion de realizar OCR coreano
        logger.info("Realizando OCR coreano en el microservidor Flask");
        // Construimos el cuerpo JSON {"image": "..."}
        ObjectNode body = mapper.createObjectNode();
        body.put("image", imageBase64);
        return sendPostJson("/ocr/korean", body);
    }

    /**
     * Realiza el inpainting enviando la imagen y los globos como objetos.
     * @param imageBase64 imagen codificada en Base64
     * @param bubbles lista de globos con las regiones a borrar
     * @return respuesta JSON cruda del servidor o null si ocurre un error
     */
    public String performInpaint(String imageBase64, List<Bubble> bubbles) {
        // Registramos la intencion de realizar inpainting
        logger.info("Realizando inpainting en el microservidor Flask");
        // Construimos el cuerpo JSON con la imagen y el arreglo de globos
        ObjectNode body = mapper.createObjectNode();
        body.put("image", imageBase64);
        ArrayNode array = body.putArray("bubbles");
        if (bubbles != null) {
            for (Bubble bubble : bubbles) {
                // Cada globo solo necesita id y coordenadas para el inpainting
                ObjectNode node = array.addObject();
                node.put("id", bubble.getId() != null ? bubble.getId() : "");
                node.put("x", bubble.getX());
                node.put("y", bubble.getY());
                node.put("width", bubble.getWidth());
                node.put("height", bubble.getHeight());
            }
        }
        return sendPostJson("/inpaint", body);
    }

    /**
     * Realiza el inpainting enviando globos y mascaras opcionales (rect/polygon/brush).
     * El contrato con Flask conserva el campo 'bubbles' y anade 'masks' solo si hay.
     * @param imageBase64 imagen codificada en Base64
     * @param bubbles globos con regiones a borrar
     * @param masks mascaras adicionales de limpieza
     * @return respuesta JSON cruda del servidor o null si ocurre un error
     */
    public String performInpaintWithMasks(String imageBase64, List<Bubble> bubbles, List<com.mangatl.models.CleaningMask> masks) {
        logger.info("Realizando inpainting con mascaras en el microservidor Flask");
        ObjectNode body = mapper.createObjectNode();
        body.put("image", imageBase64);
        ArrayNode bubbleArray = body.putArray("bubbles");
        if (bubbles != null) {
            for (Bubble bubble : bubbles) {
                ObjectNode node = bubbleArray.addObject();
                node.put("id", bubble.getId() != null ? bubble.getId() : "");
                node.put("x", bubble.getX());
                node.put("y", bubble.getY());
                node.put("width", bubble.getWidth());
                node.put("height", bubble.getHeight());
            }
        }
        if (masks != null && !masks.isEmpty()) {
            ArrayNode maskArray = body.putArray("masks");
            for (com.mangatl.models.CleaningMask mask : masks) {
                if (mask == null || mask.getRegion() == null) {
                    continue;
                }
                com.mangatl.models.Region region = mask.getRegion();
                String type = mask.getType() == null ? "rect" : mask.getType().trim().toLowerCase();
                if (("polygon".equals(type) || "brush".equals(type)) && !region.getPolygon().isEmpty()) {
                    ObjectNode node = maskArray.addObject();
                    node.put("type", type);
                    ArrayNode points = node.putArray("points");
                    for (double[] point : region.getPolygon()) {
                        ArrayNode pair = points.addArray();
                        pair.add(point[0]);
                        pair.add(point[1]);
                    }
                    if ("brush".equals(type)) {
                        double radius = 6.0;
                        String radiusText = mask.getParameters().get("radius");
                        if (radiusText != null) {
                            try {
                                radius = Double.parseDouble(radiusText);
                            } catch (NumberFormatException e) {
                                radius = 6.0;
                            }
                        }
                        node.put("radius", Math.max(1.0, radius));
                    }
                } else {
                    ObjectNode node = maskArray.addObject();
                    node.put("type", "rect");
                    node.put("x", region.getX());
                    node.put("y", region.getY());
                    node.put("width", region.getWidth());
                    node.put("height", region.getHeight());
                }
            }
        }
        return sendPostJson("/inpaint", body);
    }

    /**
     * Variante de compatibilidad que recibe los globos como JSON ya serializado.
     * @param imageBase64 imagen codificada en Base64
     * @param bubblesJson arreglo JSON con los globos
     * @return respuesta JSON cruda del servidor o null si ocurre un error
     */
    public String performInpaint(String imageBase64, String bubblesJson) {
        // Registramos la intencion de realizar inpainting
        logger.info("Realizando inpainting en el microservidor Flask");
        try {
            // Parseamos el arreglo de globos para incrustarlo como JSON real
            JsonNode bubblesNode = mapper.readTree(bubblesJson);
            if (bubblesNode == null || !bubblesNode.isArray()) {
                lastError = "bubblesJson no es un arreglo JSON valido";
                logger.error(lastError);
                return null;
            }
            ObjectNode body = mapper.createObjectNode();
            body.put("image", imageBase64);
            body.set("bubbles", bubblesNode);
            return sendPostJson("/inpaint", body);
        } catch (Exception e) {
            // Un JSON invalido se registra y se reporta como fallo
            lastError = "no se pudo parsear bubblesJson: " + e.getMessage();
            logger.error("No se pudo parsear bubblesJson: {}", e.getMessage(), e);
            return null;
        }
    }

    /**
     * Envia una peticion POST con cuerpo JSON a un endpoint del microservidor.
     * @param path ruta del endpoint (por ejemplo "/inpaint")
     * @param body cuerpo JSON construido con Jackson
     * @return cuerpo de la respuesta si el estado es 200, null en caso contrario
     */
    private String sendPostJson(String path, ObjectNode body) {
        // Construimos la URL completa y limpiamos el error anterior
        String url = baseUrl + path;
        lastError = null;
        try {
            // Serializamos el cuerpo JSON a texto
            String requestBody = mapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(requestTimeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            // Enviamos la solicitud y obtenemos la respuesta
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                // Registramos que la solicitud POST fue exitosa
                logger.debug("Solicitud POST a {} exitosa. Estado: {}", url, response.statusCode());
                return response.body();
            }
            // Extraemos el mensaje JSON de error si Flask lo envio
            String detail = extractErrorMessage(response.body());
            lastError = "HTTP " + response.statusCode() + (detail.isEmpty() ? "" : ": " + detail);
            // Registramos que la solicitud POST fallo con un codigo inesperado
            logger.warn("Solicitud POST a {} fallo. Estado: {}, Cuerpo: {}", url, response.statusCode(), response.body());
            return null;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion
            Thread.currentThread().interrupt();
            lastError = "solicitud interrumpida: " + e.getMessage();
            logger.error("Solicitud POST a {} interrumpida: {}", url, e.getMessage());
            return null;
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se devuelve null
            lastError = "no se pudo conectar con Flask en " + baseUrl + ": " + e.getMessage();
            logger.error("Error al enviar solicitud POST a {}: {}", url, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Extrae el campo "error" de una respuesta JSON de Flask.
     * @param body cuerpo de respuesta (puede ser null o no JSON)
     * @return mensaje de error o cadena vacia si no se pudo extraer
     */
    private String extractErrorMessage(String body) {
        // Protegemos contra respuestas vacias
        if (body == null || body.trim().isEmpty()) {
            return "";
        }
        try {
            // Flask devuelve {"error": "mensaje"}
            JsonNode node = mapper.readTree(body).get("error");
            if (node != null && !node.isNull()) {
                return node.asText("");
            }
        } catch (Exception e) {
            // Si no es JSON usamos el cuerpo truncado como detalle
            logger.debug("La respuesta de error de Flask no es JSON: {}", e.getMessage());
        }
        // Limitamos el texto para no mostrar respuestas gigantes en la UI
        String trimmed = body.trim();
        return trimmed.length() > 200 ? trimmed.substring(0, 200) + "..." : trimmed;
    }
}
