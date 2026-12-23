package com.mangatl.providers.translation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * OllamaProvider implementa TranslationProvider usando un servidor local de Ollama.
 * Envia el texto a traducir al endpoint /api/generate y devuelve la respuesta del modelo.
 * No requiere API key ni conexion a internet (si el modelo ya esta descargado).
 */
public class OllamaProvider implements TranslationProvider {

    // Logger para registrar llamadas y errores del provider
    private static final Logger logger = LoggerFactory.getLogger(OllamaProvider.class);
    // URL base del servidor Ollama (sin barra final)
    private final String baseUrl;
    // Nombre del modelo a usar
    private final String model;
    // Timeout de cada peticion de traduccion
    private final Duration timeout;
    // Cliente HTTP nativo de Java
    private final HttpClient httpClient;
    // Mapper JSON compartido
    private final ObjectMapper mapper = new ObjectMapper();
    // Instruccion de sistema para mantener siempre el idioma destino solicitado
    private static final String SYSTEM_PROMPT =
            "You are a professional manga translator. Translate the dialogue into the requested "
                    + "target language and reply with only the translated text, without quotes, "
                    + "notes or explanations.";
    // Palabras frecuentes del ingles para detectar respuestas en el idioma equivocado
    private static final Set<String> ENGLISH_HINTS = new HashSet<>(Arrays.asList(
            "the", "and", "you", "are", "is", "what", "this", "that", "with", "have", "will",
            "your", "just", "dont", "don't", "im", "i'm", "hey", "oh", "stop", "idiot", "damn",
            "please", "want", "know", "can", "not", "for", "from", "was", "were", "they", "them",
            "she", "he", "his", "her", "why", "how", "who", "when", "where", "but", "bye", "hello",
            "yes", "okay"));
    // Palabras y marcas frecuentes del espanol para confirmar que el idioma es correcto
    private static final Set<String> SPANISH_HINTS = new HashSet<>(Arrays.asList(
            "el", "la", "los", "las", "que", "de", "en", "un", "una", "por", "para", "con",
            "es", "esta", "está", "como", "pero", "más", "mas", "me", "te", "tu", "tú", "yo",
            "eres", "estoy", "hola", "adios", "adiós", "qué", "que", "cómo", "como", "cuando",
            "donde", "dónde", "porque", "muy", "bien", "mal", "sí", "si", "gracias", "tonto",
            "basta", "oye", "eh", "qué", "diablos", "cuerpo", "nada"));

    /**
     * Crea el provider usando la configuracion global de la aplicacion.
     */
    public OllamaProvider() {
        // Delegamos en el constructor con AppConfig
        this(AppConfig.get());
    }

    /**
     * Crea el provider a partir de AppConfig.
     * @param config configuracion con URL, modelo y timeout
     */
    public OllamaProvider(AppConfig config) {
        // Leemos los valores de configuracion y construimos el cliente
        this(config.getOllamaUrl(), config.getOllamaModel(), Duration.ofSeconds(config.getHttpTimeoutSeconds()));
    }

    /**
     * Crea el provider con parametros explicitos (util para pruebas).
     * @param baseUrl URL base de Ollama
     * @param model nombre del modelo
     * @param timeout timeout por peticion
     */
    public OllamaProvider(String baseUrl, String model, Duration timeout) {
        // Normalizamos la URL y guardamos la configuracion
        this.baseUrl = AppConfig.stripTrailingSlash(baseUrl);
        this.model = model;
        this.timeout = timeout;
        // Configuramos el cliente con timeout de conexion razonable
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /**
     * Traduce el texto usando Ollama y devuelve solo la traduccion.
     * @param text texto a traducir
     * @param sourceLanguage idioma origen ("ja" o "ko")
     * @param targetLanguage idioma destino ("es" o "en")
     * @return texto traducido
     * @throws TranslationException si Ollama no responde, falla o devuelve vacio
     */
    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage) throws TranslationException {
        // Si no hay texto que traducir devolvemos el mismo valor sin llamar a la red
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        // Normalizamos el idioma destino para las comprobaciones de calidad
        String normalizedTarget = LanguageSupport.normalize(targetLanguage);
        try {
            // Primera peticion con el prompt explicito del par de idiomas
            String translated = requestTranslation(buildPrompt(text, sourceLanguage, targetLanguage, false));
            // Si el modelo local responde en ingles cuando se pidio espanol, reintentamos
            // una vez con una correccion explicita para evitar mezclar idiomas
            if ("es".equals(normalizedTarget) && looksLikeEnglish(translated)) {
                logger.warn("Ollama devolvio una posible traduccion en ingles para espanol; reintentando");
                String corrected = requestTranslation(buildPrompt(text, sourceLanguage, targetLanguage, true));
                if (!corrected.isEmpty()) {
                    translated = corrected;
                }
            }
            logger.info("Texto traducido con Ollama (modelo {})", model);
            return translated;
        } catch (TranslationException e) {
            // Propagamos errores de contrato sin reenvasarlos
            throw e;
        } catch (Exception e) {
            // Cualquier otro fallo se registra y se propaga como TranslationException
            logger.error("Error al traducir con Ollama: {}", e.getMessage(), e);
            throw new TranslationException("no se pudo conectar con Ollama en " + baseUrl + ": " + e.getMessage(), e);
        }
    }

    /**
     * Traduce con contexto limitado y glosario anadiendolos al prompt local.
     * @param text texto original
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param context contexto limitado de pagina
     * @param glossary glosario del proyecto
     * @return traduccion limpia
     * @throws TranslationException si Ollama falla
     */
    @Override
    public String translateWithContext(String text, String sourceLanguage, String targetLanguage,
                                       String context, java.util.Map<String, String> glossary)
            throws TranslationException {
        // Sin contexto adicional mantenemos exactamente el flujo clasico
        if (context == null || context.trim().isEmpty()) {
            if (glossary == null || glossary.isEmpty()) {
                return translate(text, sourceLanguage, targetLanguage);
            }
        }
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        try {
            StringBuilder extra = new StringBuilder();
            if (context != null && !context.trim().isEmpty()) {
                extra.append("Story context (use it only to disambiguate): ")
                        .append(context.trim()).append("\n\n");
            }
            if (glossary != null && !glossary.isEmpty()) {
                extra.append("Glossary (always use these preferred translations):\n");
                for (java.util.Map.Entry<String, String> entry : glossary.entrySet()) {
                    extra.append("- ").append(entry.getKey()).append(" = ")
                            .append(entry.getValue()).append('\n');
                }
                extra.append('\n');
            }
            String prompt = extra + buildPrompt(text, sourceLanguage, targetLanguage, false);
            String translated = requestTranslation(prompt);
            logger.info("Texto traducido con Ollama y contexto (modelo {})", model);
            return translated;
        } catch (TranslationException e) {
            throw e;
        } catch (Exception e) {
            logger.error("Error al traducir con Ollama: {}", e.getMessage(), e);
            throw new TranslationException("no se pudo conectar con Ollama en " + baseUrl + ": " + e.getMessage(), e);
        }
    }

    /**
     * Envia una peticion /api/generate y devuelve la respuesta limpia del modelo.
     * @param prompt texto del prompt a enviar
     * @return traduccion limpia sin comillas ni prefijos
     * @throws Exception si la red o el contrato JSON fallan
     */
    private String requestTranslation(String prompt) throws Exception {
        // Construimos el cuerpo JSON de /api/generate
        ObjectNode body = mapper.createObjectNode();
        body.put("model", model);
        body.put("system", SYSTEM_PROMPT);
        body.put("prompt", prompt);
        body.put("stream", false);
        // Desactivamos el razonamiento si el modelo lo soporta para obtener solo texto
        body.put("think", false);
        // Temperatura baja para traducciones consistentes y fieles al idioma destino
        body.putObject("options").put("temperature", 0.2);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/generate"))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        // Enviamos la peticion y esperamos la respuesta
        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new TranslationException("Ollama respondio HTTP " + response.statusCode() + ": " + response.body());
        }
        // Extraemos y limpiamos el campo "response" de la respuesta
        JsonNode root = mapper.readTree(response.body());
        String translated = cleanResponse(root.path("response").asText(""));
        if (translated.isEmpty()) {
            throw new TranslationException("Ollama devolvio una traduccion vacia");
        }
        return translated;
    }

    /**
     * Limpia prefijos, comillas y etiquetas que algunos modelos agregan a la respuesta.
     * @param value texto crudo devuelto por Ollama
     * @return texto limpio
     */
    private static String cleanResponse(String value) {
        // Eliminamos espacios y etiquetas comunes como "Translation:" o "Traduccion:"
        if (value == null) {
            return "";
        }
        String cleaned = value.trim();
        String lower = cleaned.toLowerCase(Locale.ROOT);
        for (String prefix : Arrays.asList("translation:", "traduccion:", "traducción:", "spanish:", "español:")) {
            if (lower.startsWith(prefix)) {
                cleaned = cleaned.substring(prefix.length()).trim();
                break;
            }
        }
        // Quitamos comillas envolventes simples o dobles
        if (cleaned.length() >= 2) {
            char first = cleaned.charAt(0);
            char last = cleaned.charAt(cleaned.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')
                    || (first == '“' && last == '”')) {
                cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
            }
        }
        return cleaned;
    }

    /**
     * Heuristica ligera para detectar respuestas predominantemente en ingles.
     * Se usa solo para reintentar cuando el destino es espanol.
     * @param text texto traducido devuelto por el modelo
     * @return true si parece ingles sin rasgos claros de espanol
     */
    private static boolean looksLikeEnglish(String text) {
        // Presencia de acentos, enie o signos de apertura confirma espanol
        if (text == null || text.trim().isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches("(?s).*[áéíóúüñ¿¡].*")) {
            return false;
        }
        // Tokenizamos palabras simples para contar pistas de cada idioma
        List<String> tokens = new ArrayList<>();
        for (String raw : lower.split("[^a-z']+")) {
            if (!raw.isEmpty()) {
                tokens.add(raw);
            }
        }
        int english = 0;
        int spanish = 0;
        for (String token : tokens) {
            if (ENGLISH_HINTS.contains(token)) {
                english++;
            }
            if (SPANISH_HINTS.contains(token)) {
                spanish++;
            }
        }
        return english >= 2 && spanish == 0;
    }

    /**
     * Construye el prompt de traduccion orientado a dialogos de manga.
     * @param text texto original
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param correction true para insistir en corregir un intento en ingles
     * @return prompt completo para el modelo
     */
    private String buildPrompt(String text, String sourceLanguage, String targetLanguage, boolean correction) {
        // Pedimos una traduccion natural, exclusiva del idioma destino y sin explicaciones
        String source = LanguageSupport.englishName(sourceLanguage);
        String target = LanguageSupport.englishName(targetLanguage);
        String normalizedTarget = LanguageSupport.normalize(targetLanguage);
        StringBuilder prompt = new StringBuilder();
        if (correction) {
            prompt.append("Your previous answer used the wrong language. Rewrite it ONLY in ")
                    .append(target).append(". Do not use English.\n\n");
        }
        prompt.append("Translate the following ").append(source)
                .append(" manga dialogue into ").append(target)
                .append(" (language code: ").append(normalizedTarget).append("). ")
                .append("Write the entire answer ONLY in ").append(target).append(". ");
        if (!"en".equals(normalizedTarget)) {
            // Reforzamos que no se cuele el ingles en destinos como espanol
            prompt.append("Do not answer in English. ");
        }
        prompt.append("Reply with only the translation, without quotes, notes or explanations.\n\n")
                .append("Dialogue:\n").append(text).append("\n\n")
                .append(target).append(" translation:");
        return prompt.toString();
    }

    /**
     * Indica que Ollama es local y no requiere API key.
     * @return false
     */
    @Override
    public boolean requiresApiKey() {
        // Ollama corre en local y no usa credenciales
        return false;
    }
}
