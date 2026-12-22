package com.mangatl.providers.translation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * DeepLProvider implementa TranslationProvider usando la API HTTP de DeepL.
 * Requiere una API key configurada por el usuario (properties o entorno).
 */
public class DeepLProvider implements TranslationProvider {

    // Logger para registrar llamadas y errores del provider
    private static final Logger logger = LoggerFactory.getLogger(DeepLProvider.class);
    // Clave de API de DeepL
    private final String apiKey;
    // URL del endpoint de traduccion de DeepL
    private final String url;
    // Timeout de cada peticion
    private final Duration timeout;
    // Cliente HTTP nativo de Java
    private final HttpClient httpClient;
    // Mapper JSON para leer la respuesta
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Crea el provider usando la configuracion global de la aplicacion.
     */
    public DeepLProvider() {
        // Delegamos en el constructor con AppConfig
        this(AppConfig.get());
    }

    /**
     * Crea el provider a partir de AppConfig.
     * @param config configuracion con clave, URL y timeout
     */
    public DeepLProvider(AppConfig config) {
        // Leemos los valores de configuracion
        this(config.getDeepLApiKey(), config.getDeepLUrl(), Duration.ofSeconds(config.getHttpTimeoutSeconds()));
    }

    /**
     * Crea el provider con parametros explicitos (util para pruebas).
     * @param apiKey clave de API de DeepL
     * @param url URL del endpoint de traduccion
     * @param timeout timeout por peticion
     */
    public DeepLProvider(String apiKey, String url, Duration timeout) {
        // Guardamos la configuracion recibida
        this.apiKey = apiKey;
        this.url = url;
        this.timeout = timeout;
        // Configuramos el cliente HTTP con timeout de conexion
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Traduce el texto usando la API de DeepL.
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
            throw new TranslationException("DeepLProvider requiere una API key (deepl.api.key)");
        }
        try {
            // Construimos el cuerpo URL-encoded que espera DeepL
            String form = "auth_key=" + enc(apiKey)
                    + "&text=" + enc(text)
                    + "&source_lang=" + enc(LanguageSupport.deepLCode(sourceLanguage))
                    + "&target_lang=" + enc(LanguageSupport.deepLCode(targetLanguage));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(timeout)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                    .build();
            // Enviamos la peticion y esperamos la respuesta
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new TranslationException("DeepL respondio HTTP " + response.statusCode() + ": " + response.body());
            }
            // Extraemos translations[0].text de la respuesta
            JsonNode root = mapper.readTree(response.body());
            JsonNode translations = root.path("translations");
            if (!translations.isArray() || translations.isEmpty()) {
                throw new TranslationException("DeepL devolvio una respuesta sin traducciones");
            }
            String translated = translations.get(0).path("text").asText("");
            if (translated.isEmpty()) {
                throw new TranslationException("DeepL devolvio una traduccion vacia");
            }
            logger.info("Texto traducido con DeepL");
            return translated;
        } catch (TranslationException e) {
            // Propagamos errores de contrato sin reenvasarlos
            throw e;
        } catch (InterruptedException e) {
            // Restauramos el flag de interrupcion y propagamos
            Thread.currentThread().interrupt();
            throw new TranslationException("peticion a DeepL interrumpida", e);
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como TranslationException
            logger.error("Error al traducir con DeepL: {}", e.getMessage(), e);
            throw new TranslationException("no se pudo conectar con DeepL: " + e.getMessage(), e);
        }
    }

    /**
     * Codifica un valor para un formulario application/x-www-form-urlencoded.
     * @param value texto a codificar
     * @return valor codificado en UTF-8
     */
    private static String enc(String value) {
        // URLEncoder usa '+' para espacios, valido en formularios
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    /**
     * Indica que DeepL requiere API key.
     * @return true
     */
    @Override
    public boolean requiresApiKey() {
        // DeepL siempre requiere credenciales
        return true;
    }
}
