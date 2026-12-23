package com.mangatl.providers.translation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mangatl.config.AppConfig;
import com.mangatl.exceptions.TranslationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * GeminiProvider traduce dialogos con la API de Google Gemini.
 * Requiere una API key configurada por el usuario y se usa como alternativa
 * en la nube al motor local de traduccion.
 */
public class GeminiProvider implements TranslationProvider {

    // Logger para registrar llamadas y errores sin exponer credenciales
    private static final Logger logger = LoggerFactory.getLogger(GeminiProvider.class);
    // Instruccion de sistema para obtener solo la traduccion
    private static final String SYSTEM_PROMPT =
            "You are a professional manga translator. Translate the dialogue accurately and naturally. "
                    + "Always write the answer in the requested target language and never switch to another language. "
                    + "Keep the tone and meaning. Return only the translated text, without quotes, notes, or explanations.";

    // Clave de API de Google Gemini
    private final String apiKey;
    // URL base de los modelos de Gemini (sin barra final)
    private final String baseUrl;
    // Modelo de Gemini a usar
    private final String model;
    // Timeout de cada peticion
    private final Duration timeout;
    // Cliente HTTP nativo de Java
    private final HttpClient httpClient;
    // Mapper JSON para construir peticiones y leer respuestas
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Crea el provider usando la configuracion global de la aplicacion.
     */
    public GeminiProvider() {
        // Delegamos en el constructor con AppConfig
        this(AppConfig.get());
    }

    /**
     * Crea el provider a partir de AppConfig.
     * @param config configuracion con clave, URL, modelo y timeout
     */
    public GeminiProvider(AppConfig config) {
        // Leemos los valores de configuracion
        this(config.getGeminiApiKey(), config.getGeminiUrl(), config.getGeminiModel(),
                Duration.ofSeconds(config.getHttpTimeoutSeconds()));
    }

    /**
     * Crea el provider con parametros explicitos (util para pruebas).
     * @param apiKey clave de API de Google Gemini
     * @param baseUrl URL base de los modelos
     * @param model modelo de Gemini
     * @param timeout timeout por peticion
     */
    public GeminiProvider(String apiKey, String baseUrl, String model, Duration timeout) {
        // Guardamos la configuracion recibida
        this.apiKey = apiKey;
        this.baseUrl = AppConfig.stripTrailingSlash(baseUrl == null ? "" : baseUrl.trim());
        this.model = model == null || model.trim().isEmpty() ? "gemini-2.0-flash" : model.trim();
        this.timeout = timeout;
        // Configuramos el cliente HTTP con timeout de conexion
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Traduce el texto usando la API de Google Gemini.
     * @param text texto a traducir
     * @param sourceLanguage idioma origen ("ja" o "ko")
     * @param targetLanguage idioma destino ("es" o "en")
     * @return texto traducido
     * @throws TranslationException si falta la API key o la peticion falla
     */
    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage) throws TranslationException {
        // Si no hay texto que traducir devolvemos el mismo valor
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        // Validamos la API key antes de llamar a la red
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new TranslationException("Gemini requiere una API key (gemini.api.key)");
        }
        try {
            // Construimos el cuerpo JSON que espera Gemini
            ObjectNode body = mapper.createObjectNode();
            ArrayNode contents = body.putArray("contents");
            ObjectNode content = contents.addObject();
            content.put("role", "user");
            ArrayNode parts = content.putArray("parts");
            parts.addObject().put("text", SYSTEM_PROMPT + "\n\n"
                    + buildPrompt(text, sourceLanguage, targetLanguage));
            ObjectNode generationConfig = body.putObject("generationConfig");
            generationConfig.put("temperature", 0.2);
            generationConfig.put("maxOutputTokens", 1024);

            // La clave viaja como parametro de consulta, tal como exige Gemini
            String fullUrl = baseUrl + "/" + model + ":generateContent?key="
                    + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(fullUrl))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            // Enviamos la peticion y esperamos la respuesta
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new TranslationException("Gemini respondio HTTP " + response.statusCode() + ": " + response.body());
            }
            // Extraemos el texto de candidates[0].content.parts
            JsonNode candidates = mapper.readTree(response.body()).path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                throw new TranslationException("Gemini devolvio una respuesta sin traduccion");
            }
            JsonNode partsResponse = candidates.get(0).path("content").path("parts");
            StringBuilder translated = new StringBuilder();
            if (partsResponse.isArray()) {
                for (JsonNode part : partsResponse) {
                    translated.append(part.path("text").asText(""));
                }
            }
            if (translated.toString().trim().isEmpty()) {
                throw new TranslationException("Gemini devolvio una traduccion vacia");
            }
            logger.info("Texto traducido con Gemini");
            return translated.toString().trim();
        } catch (TranslationException e) {
            // Propagamos errores de contrato sin reenvasarlos
            throw e;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y propagamos
            Thread.currentThread().interrupt();
            throw new TranslationException("peticion a Gemini interrumpida", e);
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como TranslationException
            logger.error("Error al traducir con Gemini: {}", e.getMessage(), e);
            throw new TranslationException("no se pudo conectar con Gemini: " + e.getMessage(), e);
        }
    }

    /**
     * Construye la instruccion de traduccion enviada al modelo.
     * @param text texto original
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @return prompt listo para enviar
     */
    private static String buildPrompt(String text, String sourceLanguage, String targetLanguage) {
        // Los nombres legibles ayudan al modelo a respetar el par de idiomas
        return "Translate the following manga dialogue from " + LanguageSupport.englishName(sourceLanguage)
                + " to " + LanguageSupport.englishName(targetLanguage) + ". Return only the translation.\n\n"
                + text;
    }

    /**
     * Indica que Gemini requiere API key.
     * @return true
     */
    @Override
    public boolean requiresApiKey() {
        // Gemini siempre requiere credenciales
        return true;
    }
}
