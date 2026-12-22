package com.mangatl.providers.translation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * GoogleTranslateProvider implementa TranslationProvider usando Google Cloud
 * Translation API v2. Requiere una API key configurada por el usuario.
 */
public class GoogleTranslateProvider implements TranslationProvider {

    // Logger para registrar llamadas y errores del provider
    private static final Logger logger = LoggerFactory.getLogger(GoogleTranslateProvider.class);
    // Clave de API de Google Cloud
    private final String apiKey;
    // URL del endpoint de traduccion
    private final String url;
    // Timeout de cada peticion
    private final Duration timeout;
    // Cliente HTTP nativo de Java
    private final HttpClient httpClient;
    // Mapper JSON para construir peticiones y leer respuestas
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Crea el provider usando la configuracion global de la aplicacion.
     */
    public GoogleTranslateProvider() {
        // Delegamos en el constructor con AppConfig
        this(AppConfig.get());
    }

    /**
     * Crea el provider a partir de AppConfig.
     * @param config configuracion con clave, URL y timeout
     */
    public GoogleTranslateProvider(AppConfig config) {
        // Leemos los valores de configuracion
        this(config.getGoogleApiKey(), config.getGoogleTranslateUrl(), Duration.ofSeconds(config.getHttpTimeoutSeconds()));
    }

    /**
     * Crea el provider con parametros explicitos (util para pruebas).
     * @param apiKey clave de API de Google Cloud
     * @param url URL del endpoint de traduccion
     * @param timeout timeout por peticion
     */
    public GoogleTranslateProvider(String apiKey, String url, Duration timeout) {
        // Guardamos la configuracion recibida
        this.apiKey = apiKey;
        this.url = url;
        this.timeout = timeout;
        // Configuramos el cliente HTTP con timeout de conexion
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Traduce el texto usando Google Cloud Translation v2.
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
            throw new TranslationException("GoogleTranslateProvider requiere una API key (google.api.key)");
        }
        try {
            // Construimos el cuerpo JSON de la peticion
            ObjectNode body = mapper.createObjectNode();
            body.put("q", text);
            body.put("source", LanguageSupport.normalize(sourceLanguage));
            body.put("target", LanguageSupport.normalize(targetLanguage));
            body.put("format", "text");

            String fullUrl = url + (url.contains("?") ? "&" : "?") + "key="
                    + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(fullUrl))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            // Enviamos la peticion y esperamos la respuesta
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new TranslationException("Google Translate respondio HTTP " + response.statusCode() + ": " + response.body());
            }
            // Extraemos data.translations[0].translatedText de la respuesta
            JsonNode root = mapper.readTree(response.body());
            JsonNode translations = root.path("data").path("translations");
            if (!translations.isArray() || translations.isEmpty()) {
                throw new TranslationException("Google Translate devolvio una respuesta sin traducciones");
            }
            String translated = unescapeHtml(translations.get(0).path("translatedText").asText(""));
            if (translated.isEmpty()) {
                throw new TranslationException("Google Translate devolvio una traduccion vacia");
            }
            logger.info("Texto traducido con Google Translate");
            return translated;
        } catch (TranslationException e) {
            // Propagamos errores de contrato sin reenvasarlos
            throw e;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y propagamos
            Thread.currentThread().interrupt();
            throw new TranslationException("peticion a Google Translate interrumpida", e);
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como TranslationException
            logger.error("Error al traducir con Google Translate: {}", e.getMessage(), e);
            throw new TranslationException("no se pudo conectar con Google Translate: " + e.getMessage(), e);
        }
    }

    /**
     * Desescapa las entidades HTML basicas que devuelve Google Translate.
     * @param value texto posiblemente escapado
     * @return texto desescapado
     */
    private static String unescapeHtml(String value) {
        // Reemplazamos las entidades mas comunes que introduce la API
        return value
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    /**
     * Indica que Google Translate requiere API key.
     * @return true
     */
    @Override
    public boolean requiresApiKey() {
        // Google Cloud Translation siempre requiere credenciales
        return true;
    }
}
