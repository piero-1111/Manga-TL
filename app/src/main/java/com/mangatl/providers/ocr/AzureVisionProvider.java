package com.mangatl.providers.ocr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Base64;
import java.util.List;

/**
 * AzureVisionProvider implementa OcrProvider usando Azure AI Vision
 * (Image Analysis 4.0, feature "read"). Requiere API key y endpoint del recurso.
 */
public class AzureVisionProvider implements OcrProvider {

    // Logger para registrar llamadas y errores del provider
    private static final Logger logger = LoggerFactory.getLogger(AzureVisionProvider.class);
    // Version de la API de Image Analysis 4.0
    private static final String API_VERSION = "2023-10-01";
    // Clave de suscripcion de Azure
    private final String apiKey;
    // Endpoint base del recurso (por ejemplo https://mi-recurso.cognitiveservices.azure.com)
    private final String endpointUrl;
    // Idioma configurado para el reconocimiento
    private final String language;
    // Cliente HTTP nativo de Java
    private final HttpClient httpClient;
    // Mapper JSON para leer respuestas
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Constructor con clave y endpoint usando japones por defecto.
     * @param apiKey clave de Azure Computer Vision
     * @param endpointUrl endpoint base del recurso de Azure
     */
    public AzureVisionProvider(String apiKey, String endpointUrl) {
        // Delegamos en el constructor completo con japones
        this(apiKey, endpointUrl, "ja");
    }

    /**
     * Constructor completo para configurar endpoint e idioma.
     * @param apiKey clave de Azure Computer Vision
     * @param endpointUrl endpoint base del recurso de Azure
     * @param language codigo de idioma ("ja" o "ko")
     */
    public AzureVisionProvider(String apiKey, String endpointUrl, String language) {
        // Guardamos la configuracion recibida
        this.apiKey = apiKey;
        this.endpointUrl = endpointUrl != null ? endpointUrl : "";
        this.language = language != null ? language : "ja";
        // Configuramos el cliente HTTP con timeout de conexion
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Envia la imagen a Azure AI Vision y convierte las lineas detectadas en globos.
     * @param imageBase64 imagen codificada en Base64
     * @return lista de Bubble detectados
     * @throws OcrException si falta configuracion o la peticion falla
     */
    @Override
    public List<Bubble> detectBubbles(String imageBase64) throws OcrException {
        // Validamos la configuracion minima antes de llamar a la red
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new OcrException("AzureVisionProvider requiere una API key");
        }
        if (endpointUrl == null || endpointUrl.trim().isEmpty()) {
            throw new OcrException("AzureVisionProvider requiere el endpoint del recurso");
        }
        try {
            // Decodificamos la imagen para enviarla como bytes binarios
            byte[] imageBytes = Base64.getDecoder().decode(imageBase64);
            // Construimos la URL del analisis con la feature de lectura
            String url = endpointUrl.replaceAll("/+$", "")
                    + "/computervision/imageanalysis:analyze?api-version=" + API_VERSION
                    + "&features=read&language=" + URLEncoder.encode(language, StandardCharsets.UTF_8.name());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("Ocp-Apim-Subscription-Key", apiKey)
                    .header("Content-Type", "application/octet-stream")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(imageBytes))
                    .build();
            // Enviamos la peticion sincronamente
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new OcrException("Azure Vision respondio HTTP " + response.statusCode() + ": " + response.body());
            }
            // Parseamos la respuesta
            return parseResponse(response.body());
        } catch (OcrException e) {
            // Propagamos errores de contrato o de HTTP sin reenvasarlos
            throw e;
        } catch (IllegalArgumentException e) {
            // Base64 invalido: lo reportamos como OcrException
            throw new OcrException("imagen base64 invalida para AzureVisionProvider", e);
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y propagamos
            Thread.currentThread().interrupt();
            throw new OcrException("peticion a Azure Vision interrumpida", e);
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como OcrException
            logger.error("Error al llamar a Azure Vision: {}", e.getMessage(), e);
            throw new OcrException("error al llamar a Azure Vision: " + e.getMessage(), e);
        }
    }

    /**
     * Parsea la respuesta de Azure extrayendo lineas con texto y caja delimitadora.
     * @param responseBody cuerpo JSON devuelto por Azure
     * @return lista de Bubble detectados
     * @throws OcrException si la respuesta es invalida
     */
    private List<Bubble> parseResponse(String responseBody) throws OcrException {
        try {
            JsonNode root = mapper.readTree(responseBody);
            JsonNode readResult = root.path("readResult");
            if (readResult.isMissingNode()) {
                throw new OcrException("respuesta invalida de Azure Vision: falta 'readResult'");
            }
            List<Bubble> bubbles = new ArrayList<>();
            for (JsonNode block : readResult.path("blocks")) {
                for (JsonNode line : block.path("lines")) {
                    // Leemos el texto y los puntos del poligono delimitador
                    String text = line.path("text").asText("").trim();
                    JsonNode polygon = line.path("boundingPolygon");
                    if (text.isEmpty() || !polygon.isArray() || polygon.isEmpty()) {
                        continue;
                    }
                    int minX = Integer.MAX_VALUE;
                    int minY = Integer.MAX_VALUE;
                    int maxX = Integer.MIN_VALUE;
                    int maxY = Integer.MIN_VALUE;
                    for (JsonNode point : polygon) {
                        // Calculamos los extremos del poligono
                        int x = point.path("x").asInt(0);
                        int y = point.path("y").asInt(0);
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                    int width = maxX - minX;
                    int height = maxY - minY;
                    if (width <= 0 || height <= 0) {
                        continue;
                    }
                    bubbles.add(new Bubble(String.valueOf(bubbles.size() + 1), minX, minY, width, height, text, null, false));
                }
            }
            logger.info("Azure Vision detecto {} globos", bubbles.size());
            return bubbles;
        } catch (OcrException e) {
            // Propagamos errores de contrato ya generados
            throw e;
        } catch (Exception e) {
            // Un JSON malformado se reporta como OcrException
            throw new OcrException("respuesta invalida de Azure Vision: " + e.getMessage(), e);
        }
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
