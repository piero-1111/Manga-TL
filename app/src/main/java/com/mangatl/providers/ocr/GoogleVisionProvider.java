package com.mangatl.providers.ocr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * GoogleVisionProvider implementa OcrProvider usando Google Cloud Vision
 * (TEXT_DETECTION). Requiere una API key configurada por el usuario.
 */
public class GoogleVisionProvider implements OcrProvider {

    // Logger para registrar llamadas y errores del provider
    private static final Logger logger = LoggerFactory.getLogger(GoogleVisionProvider.class);
    // Endpoint publico de Google Vision (puede sobreescribirse para pruebas)
    private static final String DEFAULT_ENDPOINT = "https://vision.googleapis.com/v1/images:annotate";
    // Clave de API de Google Cloud
    private final String apiKey;
    // URL del endpoint a invocar
    private final String endpointUrl;
    // Idioma que se anuncia a Google Vision
    private final String language;
    // Cliente HTTP nativo de Java
    private final HttpClient httpClient;
    // Mapper JSON para construir peticiones y leer respuestas
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Constructor con la API key usando el endpoint por defecto y japones.
     * @param apiKey clave de API de Google Cloud Vision
     */
    public GoogleVisionProvider(String apiKey) {
        // Delegamos en el constructor completo con valores por defecto
        this(apiKey, DEFAULT_ENDPOINT, "ja");
    }

    /**
     * Constructor completo para configurar endpoint e idioma.
     * @param apiKey clave de API de Google Cloud Vision
     * @param endpointUrl URL del endpoint (util para pruebas locales)
     * @param language codigo de idioma ("ja" o "ko")
     */
    public GoogleVisionProvider(String apiKey, String endpointUrl, String language) {
        // Guardamos la configuracion recibida
        this.apiKey = apiKey;
        this.endpointUrl = endpointUrl != null ? endpointUrl : DEFAULT_ENDPOINT;
        this.language = language != null ? language : "ja";
        // Configuramos el cliente HTTP con timeout de conexion
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Envia la imagen a Google Vision y convierte los parrafos detectados en globos.
     * @param imageBase64 imagen codificada en Base64
     * @return lista de Bubble detectados
     * @throws OcrException si falta la API key o la peticion falla
     */
    @Override
    public List<Bubble> detectBubbles(String imageBase64) throws OcrException {
        // Validamos la configuracion minima antes de llamar a la red
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new OcrException("GoogleVisionProvider requiere una API key");
        }
        // Construimos el cuerpo JSON de la peticion
        ObjectNode root = mapper.createObjectNode();
        ArrayNode requests = root.putArray("requests");
        ObjectNode requestNode = requests.addObject();
        requestNode.putObject("image").put("content", imageBase64);
        ObjectNode feature = requestNode.putArray("features").addObject();
        feature.put("type", "TEXT_DETECTION");
        requestNode.putObject("imageContext").putArray("languageHints").add(language);

        try {
            // Serializamos el cuerpo y construimos la URL con la clave
            String body = mapper.writeValueAsString(root);
            String url = endpointUrl + "?key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            // Enviamos la peticion sincronamente
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new OcrException("Google Vision respondio HTTP " + response.statusCode() + ": " + response.body());
            }
            // Parseamos la respuesta
            return parseResponse(response.body());
        } catch (OcrException e) {
            // Propagamos errores de contrato o de HTTP sin reenvasarlos
            throw e;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y propagamos
            Thread.currentThread().interrupt();
            throw new OcrException("peticion a Google Vision interrumpida", e);
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como OcrException
            logger.error("Error al llamar a Google Vision: {}", e.getMessage(), e);
            throw new OcrException("error al llamar a Google Vision: " + e.getMessage(), e);
        }
    }

    /**
     * Parsea la respuesta de Google Vision extrayendo parrafos con su texto y caja.
     * @param responseBody cuerpo JSON devuelto por Google Vision
     * @return lista de Bubble detectados
     * @throws OcrException si la respuesta es invalida o contiene un error
     */
    private List<Bubble> parseResponse(String responseBody) throws OcrException {
        try {
            JsonNode root = mapper.readTree(responseBody);
            JsonNode responses = root.path("responses");
            if (!responses.isArray() || responses.isEmpty()) {
                throw new OcrException("respuesta invalida de Google Vision: falta 'responses'");
            }
            JsonNode first = responses.get(0);
            if (first.has("error")) {
                throw new OcrException("Google Vision devolvio error: " + first.path("error").path("message").asText());
            }

            List<Bubble> bubbles = new ArrayList<>();
            JsonNode pages = first.path("fullTextAnnotation").path("pages");
            for (JsonNode page : pages) {
                for (JsonNode block : page.path("blocks")) {
                    for (JsonNode paragraph : block.path("paragraphs")) {
                        // Construimos el texto del parrafo uniendo palabras y simbolos
                        StringBuilder text = new StringBuilder();
                        for (JsonNode word : paragraph.path("words")) {
                            if (text.length() > 0 && !isCjkLanguage()) {
                                text.append(' ');
                            }
                            for (JsonNode symbol : word.path("symbols")) {
                                text.append(symbol.path("text").asText(""));
                            }
                        }
                        String paragraphText = text.toString().trim();
                        if (paragraphText.isEmpty()) {
                            continue;
                        }
                        // Calculamos la caja delimitadora a partir de los vertices
                        int[] box = boundingBox(paragraph.path("boundingBox").path("vertices"));
                        if (box[2] <= 0 || box[3] <= 0) {
                            continue;
                        }
                        bubbles.add(new Bubble(String.valueOf(bubbles.size() + 1), box[0], box[1], box[2], box[3], paragraphText, null, false));
                    }
                }
            }

            // Respaldo: si no hay fullTextAnnotation usamos textAnnotations[1..]
            if (bubbles.isEmpty() && first.path("textAnnotations").isArray() && first.path("textAnnotations").size() > 1) {
                for (int i = 1; i < first.path("textAnnotations").size(); i++) {
                    JsonNode annotation = first.path("textAnnotations").get(i);
                    String text = annotation.path("description").asText("").trim();
                    int[] box = boundingBox(annotation.path("boundingPoly").path("vertices"));
                    if (text.isEmpty() || box[2] <= 0 || box[3] <= 0) {
                        continue;
                    }
                    bubbles.add(new Bubble(String.valueOf(bubbles.size() + 1), box[0], box[1], box[2], box[3], text, null, false));
                }
            }
            logger.info("Google Vision detecto {} globos", bubbles.size());
            return bubbles;
        } catch (OcrException e) {
            // Propagamos errores de contrato ya generados
            throw e;
        } catch (Exception e) {
            // Un JSON malformado se reporta como OcrException
            throw new OcrException("respuesta invalida de Google Vision: " + e.getMessage(), e);
        }
    }

    /**
     * Indica si el idioma es CJK, donde las palabras no se separan con espacios.
     * @return true para japones o coreano
     */
    private boolean isCjkLanguage() {
        // Japones y coreano se escriben sin espacios entre palabras
        return "ja".equals(language) || "ko".equals(language);
    }

    /**
     * Calcula la caja delimitadora (x, y, width, height) a partir de vertices.
     * @param vertices arreglo JSON de vertices con x e y
     * @return arreglo [x, y, width, height]
     */
    private static int[] boundingBox(JsonNode vertices) {
        // Inicializamos con valores extremos para calcular min/max
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        if (vertices != null && vertices.isArray()) {
            for (JsonNode vertex : vertices) {
                // Google omite coordenadas iguales a cero; asInt(0) las cubre
                int x = vertex.path("x").asInt(0);
                int y = vertex.path("y").asInt(0);
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
        }
        if (minX == Integer.MAX_VALUE) {
            return new int[]{0, 0, 0, 0};
        }
        return new int[]{minX, minY, maxX - minX, maxY - minY};
    }

    /**
     * Devuelve el idioma que procesa este provider.
     * @return codigo de idioma
     */
    @Override
    public String getSupportedLanguage() {
        // Devolvemos el idioma configurado al crear el provider
        return language;
    }
}
