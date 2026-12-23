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
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * AnthropicProvider traduce dialogos con la API de mensajes de Anthropic Claude.
 * Requiere una API key configurada por el usuario y se usa como alternativa
 * en la nube al motor local de traduccion.
 */
public class AnthropicProvider implements TranslationProvider {

    // Logger para registrar llamadas y errores sin exponer credenciales
    private static final Logger logger = LoggerFactory.getLogger(AnthropicProvider.class);
    // Version estable del contrato de la API de Anthropic
    private static final String API_VERSION = "2023-06-01";
    // Instruccion de sistema para obtener solo la traduccion
    private static final String SYSTEM_PROMPT =
            "You are a professional manga translator. Translate the dialogue accurately and naturally. "
                    + "Always write the answer in the requested target language and never switch to another language. "
                    + "Keep the tone and meaning. Return only the translated text, without quotes, notes, or explanations.";

    // Clave de API de Anthropic
    private final String apiKey;
    // URL del endpoint de mensajes
    private final String url;
    // Modelo de Claude a usar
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
    public AnthropicProvider() {
        // Delegamos en el constructor con AppConfig
        this(AppConfig.get());
    }

    /**
     * Crea el provider a partir de AppConfig.
     * @param config configuracion con clave, URL, modelo y timeout
     */
    public AnthropicProvider(AppConfig config) {
        // Leemos los valores de configuracion
        this(config.getAnthropicApiKey(), config.getAnthropicUrl(), config.getAnthropicModel(),
                Duration.ofSeconds(config.getHttpTimeoutSeconds()));
    }

    /**
     * Crea el provider con parametros explicitos (util para pruebas).
     * @param apiKey clave de API de Anthropic
     * @param url URL del endpoint de mensajes
     * @param model modelo de Claude
     * @param timeout timeout por peticion
     */
    public AnthropicProvider(String apiKey, String url, String model, Duration timeout) {
        // Guardamos la configuracion recibida
        this.apiKey = apiKey;
        this.url = url;
        this.model = model == null || model.trim().isEmpty() ? "claude-3-5-haiku-latest" : model.trim();
        this.timeout = timeout;
        // Configuramos el cliente HTTP con timeout de conexion
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Traduce el texto usando la API de Anthropic Claude.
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
            throw new TranslationException("Claude requiere una API key (anthropic.api.key)");
        }
        try {
            // Construimos el cuerpo JSON que espera Anthropic
            ObjectNode body = mapper.createObjectNode();
            body.put("model", model);
            body.put("max_tokens", 1024);
            body.put("system", SYSTEM_PROMPT);
            ArrayNode messages = body.putArray("messages");
            ObjectNode message = messages.addObject();
            message.put("role", "user");
            message.put("content", buildPrompt(text, sourceLanguage, targetLanguage));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", API_VERSION)
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            // Enviamos la peticion y esperamos la respuesta
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new TranslationException("Claude respondio HTTP " + response.statusCode() + ": " + response.body());
            }
            // Extraemos el texto de los bloques content de la respuesta
            JsonNode content = mapper.readTree(response.body()).path("content");
            if (!content.isArray() || content.isEmpty()) {
                throw new TranslationException("Claude devolvio una respuesta sin traduccion");
            }
            StringBuilder translated = new StringBuilder();
            for (JsonNode block : content) {
                if ("text".equals(block.path("type").asText(""))) {
                    translated.append(block.path("text").asText(""));
                }
            }
            if (translated.toString().trim().isEmpty()) {
                throw new TranslationException("Claude devolvio una traduccion vacia");
            }
            logger.info("Texto traducido con Claude");
            return translated.toString().trim();
        } catch (TranslationException e) {
            // Propagamos errores de contrato sin reenvasarlos
            throw e;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y propagamos
            Thread.currentThread().interrupt();
            throw new TranslationException("peticion a Claude interrumpida", e);
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como TranslationException
            logger.error("Error al traducir con Claude: {}", e.getMessage(), e);
            throw new TranslationException("no se pudo conectar con Claude: " + e.getMessage(), e);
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
     * Indica que Claude requiere API key.
     * @return true
     */
    @Override
    public boolean requiresApiKey() {
        // Claude siempre requiere credenciales
        return true;
    }
}
