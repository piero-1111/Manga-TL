package com.mangatl.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

/**
 * AppConfig centraliza toda la configuracion de la aplicacion de escritorio.
 * Evita URLs, puertos, rutas y credenciales hardcodeadas en el codigo:
 * los valores se leen de un archivo properties del usuario y de variables
 * de entorno, con valores por defecto seguros para desarrollo local.
 */
public final class AppConfig {

    // Logger para registrar la carga de configuracion y valores relevantes
    private static final Logger logger = LoggerFactory.getLogger(AppConfig.class);

    // Instancia unica (singleton) usada por los componentes en produccion
    private static AppConfig instance;

    // Propiedades cargadas desde el archivo de configuracion del usuario
    private final Properties properties;

    /**
     * Crea una configuracion a partir de un conjunto de propiedades.
     * @param properties propiedades base (se pueden sobreescribir con entorno)
     */
    public AppConfig(Properties properties) {
        // Copiamos las propiedades para no modificar el objeto recibido
        this.properties = new Properties();
        if (properties != null) {
            this.properties.putAll(properties);
        }
    }

    /**
     * Obtiene la instancia compartida de configuracion.
     * @return instancia unica de AppConfig
     */
    public static synchronized AppConfig get() {
        // Creamos la instancia la primera vez que se solicita
        if (instance == null) {
            instance = loadDefault();
        }
        return instance;
    }

    /**
     * Reemplaza la instancia compartida (util para pruebas).
     * @param config nueva configuracion a usar por los componentes
     */
    public static synchronized void setInstance(AppConfig config) {
        // Permitimos inyectar una configuracion de prueba
        instance = config;
    }

    /**
     * Restablece la instancia compartida para forzar una nueva carga.
     */
    public static synchronized void reset() {
        // Eliminamos la referencia para que get() vuelva a cargar el archivo
        instance = null;
    }

    /**
     * Carga la configuracion desde ~/.mangatl/config.properties si existe.
     * @return configuracion cargada con valores por defecto aplicables
     */
    private static AppConfig loadDefault() {
        // Cargamos el archivo del usuario (si existe) con valores por defecto aplicables
        return loadFrom(resolveConfigPath());
    }

    /**
     * Carga una configuracion desde una ruta concreta.
     * @param configPath ruta al archivo properties (puede ser null o no existir)
     * @return configuracion cargada
     */
    static AppConfig loadFrom(Path configPath) {
        // Creamos un contenedor de propiedades vacio
        Properties props = new Properties();
        if (configPath != null && Files.isRegularFile(configPath)) {
            try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                // Leemos el archivo properties en UTF-8 para admitir comentarios en espanol
                props.load(reader);
                logger.info("Configuracion cargada desde {}", configPath);
            } catch (IOException e) {
                logger.warn("No se pudo leer el archivo de configuracion {}: {}", configPath, e.getMessage());
            }
        } else {
            logger.info("Sin archivo de configuracion de usuario; se usan valores por defecto");
        }
        return new AppConfig(props);
    }

    /**
     * Devuelve la ruta del archivo de configuracion del usuario.
     * @return ruta al config.properties
     */
    public static Path getConfigFilePath() {
        // Se expone para mostrarla en la pantalla de ajustes
        return resolveConfigPath();
    }

    /**
     * Devuelve la carpeta donde se guardan los proyectos de traduccion.
     * Se puede sobreescribir con la clave "projects.dir" o MANGATL_PROJECTS_DIR.
     * @return ruta absoluta de la carpeta de proyectos
     */
    public Path getProjectsDir() {
        // Permitimos configurar una ubicacion explicita para backups o pruebas
        String configured = get("projects.dir", "");
        if (configured != null && !configured.trim().isEmpty()) {
            return Paths.get(configured.trim()).toAbsolutePath().normalize();
        }
        // Por defecto usamos una subcarpeta privada dentro del home del usuario
        String home = System.getProperty("user.home");
        if (home == null || home.trim().isEmpty()) {
            return Paths.get("mangatl-projects").toAbsolutePath().normalize();
        }
        return Paths.get(home, ".mangatl", "projects").toAbsolutePath().normalize();
    }

    /**
     * Determina la ruta del archivo de configuracion del usuario.
     * @return ruta al config.properties (puede no existir todavia)
     */
    private static Path resolveConfigPath() {
        // Permitimos sobreescribir la ruta con una propiedad del sistema para pruebas
        String override = System.getProperty("mangatl.config");
        if (override != null && !override.trim().isEmpty()) {
            return Paths.get(override.trim());
        }
        // Por defecto usamos la carpeta del usuario
        String home = System.getProperty("user.home");
        if (home == null || home.trim().isEmpty()) {
            return null;
        }
        return Paths.get(home, ".mangatl", "config.properties");
    }

    /**
     * Sobreescribe un valor de configuracion en memoria.
     * Si el valor es nulo o vacio se elimina la propiedad para dejar actuar al valor por defecto.
     * @param key clave de configuracion
     * @param value nuevo valor (se recorta)
     */
    public synchronized void set(String key, String value) {
        // Validamos la clave para evitar propiedades corruptas
        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("La clave de configuracion no puede estar vacia");
        }
        if (value == null || value.trim().isEmpty()) {
            properties.remove(key);
        } else {
            properties.setProperty(key, value.trim());
        }
    }

    /**
     * Guarda la configuracion actual en el archivo del usuario.
     * @throws IOException si no se puede escribir el archivo
     */
    public synchronized void save() throws IOException {
        // Usamos la ruta estandar del usuario (o el override de pruebas)
        save(resolveConfigPath());
    }

    /**
     * Guarda la configuracion en una ruta concreta de forma atomica y con permisos privados.
     * @param configPath archivo de destino
     * @throws IOException si no se puede crear el directorio o escribir el archivo
     */
    public synchronized void save(Path configPath) throws IOException {
        if (configPath == null) {
            throw new IOException("No se pudo resolver la ruta del archivo de configuracion");
        }
        Path target = configPath.toAbsolutePath();
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        // Escribimos en un archivo temporal para no corromper la configuracion si falla
        Path temp = Files.createTempFile(parent, "config", ".tmp");
        try {
            restrictFilePermissions(temp);
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                properties.store(writer, "MangaTL configuration - private user settings");
            }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                // Algunos sistemas de archivos no soportan movimientos atomicos
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            restrictFilePermissions(target);
            logger.info("Configuracion guardada en {}", target);
        } finally {
            // Si algo fallo, limpiamos el temporal sin tapar la excepcion original
            try {
                Files.deleteIfExists(temp);
            } catch (IOException e) {
                logger.debug("No se pudo limpiar el temporal {}: {}", temp, e.getMessage());
            }
        }
    }

    /**
     * Restringe el acceso al archivo de configuracion al usuario actual.
     * En sistemas POSIX aplica rw------- y en Windows reemplaza la ACL por solo el propietario.
     * @param file archivo a proteger
     */
    private static void restrictFilePermissions(Path file) {
        try {
            java.nio.file.attribute.PosixFileAttributeView posix = Files.getFileAttributeView(
                    file, java.nio.file.attribute.PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
            if (posix != null) {
                // Solo lectura/escritura para el propietario
                posix.setPermissions(PosixFilePermissions.fromString("rw-------"));
                return;
            }
        } catch (UnsupportedOperationException | IOException e) {
            logger.debug("No se pudieron aplicar permisos POSIX a {}: {}", file, e.getMessage());
        }
        try {
            AclFileAttributeView aclView = Files.getFileAttributeView(
                    file, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
            if (aclView != null) {
                UserPrincipal owner = aclView.getOwner();
                if (owner != null) {
                    // Eliminamos entradas heredadas y dejamos solo al propietario
                    AclEntry ownerOnly = AclEntry.newBuilder()
                            .setType(AclEntryType.ALLOW)
                            .setPrincipal(owner)
                            .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                            .build();
                    aclView.setAcl(Collections.singletonList(ownerOnly));
                }
            }
        } catch (IOException | UnsupportedOperationException e) {
            logger.warn("No se pudieron restringir los permisos de {}: {}", file, e.getMessage());
        }
    }

    /**
     * Obtiene un valor de configuracion: propiedades, luego variable de entorno.
     * @param key clave en el archivo properties (por ejemplo "flask.port")
     * @param fallback valor por defecto si no esta definido
     * @return valor configurado o el fallback
     */
    public String get(String key, String fallback) {
        // Prioridad 1: valor del archivo properties
        String value = properties.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            // Prioridad 2: variable de entorno MANGATL_<CLAVE_EN_MAYUSCULAS>
            String envName = toEnvName(key);
            value = System.getenv(envName);
        }
        // Si sigue vacio devolvemos el valor por defecto
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    /**
     * Convierte una clave tipo "flask.port" en variable de entorno "MANGATL_FLASK_PORT".
     * @param key clave de configuracion
     * @return nombre de la variable de entorno asociada
     */
    static String toEnvName(String key) {
        // Reemplazamos puntos y guiones por guiones bajos y pasamos a mayusculas
        return "MANGATL_" + key.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_');
    }

    /**
     * Host del microservidor Flask local.
     * @return host configurado (por defecto 127.0.0.1)
     */
    public String getFlaskHost() {
        // Solo deberia apuntar a loopback salvo configuracion explicita
        return get("flask.host", "127.0.0.1");
    }

    /**
     * Puerto del microservidor Flask local.
     * @return puerto configurado (por defecto 5000)
     */
    public int getFlaskPort() {
        // Leemos el entero y protegemos ante valores invalidos
        return getInt("flask.port", 5000);
    }

    /**
     * URL base HTTP del microservidor Flask.
     * @return URL base sin barra final
     */
    public String getFlaskBaseUrl() {
        // Construimos la URL a partir de host y puerto configurados
        return "http://" + getFlaskHost() + ":" + getFlaskPort();
    }

    /**
     * Comando o ruta del interprete Python que ejecuta el microservidor Flask.
     * @return comando configurado o la ruta del venv del proyecto si existe
     */
    public String getFlaskPythonCommand() {
        // Respetamos la configuracion explicita del usuario
        String configured = get("flask.python", null);
        if (configured != null) {
            return configured;
        }
        // Buscamos el entorno virtual embebido en la carpeta flask/ del proyecto
        Optional<Path> root = findProjectRoot();
        if (root.isPresent()) {
            Path windowsVenv = root.get().resolve("flask").resolve("venv").resolve("Scripts").resolve("python.exe");
            if (Files.isRegularFile(windowsVenv)) {
                return windowsVenv.toAbsolutePath().toString();
            }
            Path unixVenv = root.get().resolve("flask").resolve("venv").resolve("bin").resolve("python");
            if (Files.isRegularFile(unixVenv)) {
                return unixVenv.toAbsolutePath().toString();
            }
        }
        // Ultimo recurso: el python del PATH del sistema
        return "python";
    }

    /**
     * Ruta absoluta al script app.py del microservidor Flask.
     * @return ruta al script o null si no se encuentra en el proyecto
     */
    public String getFlaskScriptPath() {
        // Respetamos una ruta configurada explicitamente
        String configured = get("flask.script", null);
        if (configured != null) {
            return configured;
        }
        // Buscamos flask/app.py dentro de la raiz del proyecto
        Optional<Path> root = findProjectRoot();
        if (root.isPresent()) {
            Path script = root.get().resolve("flask").resolve("app.py");
            if (Files.isRegularFile(script)) {
                return script.toAbsolutePath().toString();
            }
        }
        logger.warn("No se encontro flask/app.py; configure flask.script en config.properties");
        return null;
    }

    /**
     * Segundos maximos de espera para que Flask responda al arrancar.
     * @return timeout en segundos (por defecto 15)
     */
    public int getFlaskStartupTimeoutSeconds() {
        // Convertimos el valor configurado a entero
        return getInt("flask.startup.timeout.seconds", 15);
    }

    /**
     * Segundos maximos de espera para peticiones HTTP largas (OCR/inpainting/traduccion).
     * @return timeout en segundos (por defecto 120)
     */
    public int getHttpTimeoutSeconds() {
        // Convertimos el valor configurado a entero
        return getInt("http.timeout.seconds", 120);
    }

    /**
     * URL base del servidor local de Ollama.
     * @return URL sin barra final (por defecto http://127.0.0.1:11434)
     */
    public String getOllamaUrl() {
        // Valor por defecto del Ollama local
        return stripTrailingSlash(get("ollama.url", "http://127.0.0.1:11434"));
    }

    /**
     * Modelo de Ollama usado para traducir.
     * @return nombre del modelo configurado
     */
    public String getOllamaModel() {
        // Modelo por defecto razonable para traduccion local
        return get("ollama.model", "qwen2.5:7b");
    }

    /**
     * Proveedor de traduccion activo: ollama, deepl o google.
     * @return identificador del proveedor
     */
    public String getTranslationProviderName() {
        // Normalizamos a minusculas para comparar sin ambiguedad
        return get("translation.provider", "ollama").toLowerCase(Locale.ROOT);
    }

    /**
     * URL del endpoint de traduccion de DeepL.
     * @return URL configurada
     */
    public String getDeepLUrl() {
        // Por defecto usamos el endpoint gratuito de DeepL
        return get("deepl.url", "https://api-free.deepl.com/v2/translate");
    }

    /**
     * Clave de API de DeepL.
     * @return clave configurada o cadena vacia
     */
    public String getDeepLApiKey() {
        // Nunca hardcodeamos credenciales; se leen de properties o entorno
        return get("deepl.api.key", "");
    }

    /**
     * URL del endpoint de Anthropic Claude.
     * @return URL configurada
     */
    public String getAnthropicUrl() {
        // Endpoint oficial de mensajes de Anthropic
        return get("anthropic.url", "https://api.anthropic.com/v1/messages");
    }

    /**
     * Clave de API de Anthropic Claude.
     * @return clave configurada o cadena vacia
     */
    public String getAnthropicApiKey() {
        // Nunca hardcodeamos credenciales; se leen de properties o entorno
        return get("anthropic.api.key", "");
    }

    /**
     * Modelo de Claude usado para traducir.
     * @return identificador del modelo configurado
     */
    public String getAnthropicModel() {
        // Modelo economico y rapido adecuado para dialogos de manga
        return get("anthropic.model", "claude-3-5-haiku-latest");
    }

    /**
     * URL base de la API de Google Gemini.
     * @return URL base configurada
     */
    public String getGeminiUrl() {
        // Endpoint oficial de Gemini; el modelo y la clave se agregan al construir la peticion
        return get("gemini.url", "https://generativelanguage.googleapis.com/v1beta/models");
    }

    /**
     * Clave de API de Google Gemini.
     * @return clave configurada o cadena vacia
     */
    public String getGeminiApiKey() {
        // Nunca hardcodeamos credenciales; se leen de properties o entorno
        return get("gemini.api.key", "");
    }

    /**
     * Modelo de Gemini usado para traducir.
     * @return identificador del modelo configurado
     */
    public String getGeminiModel() {
        // Modelo rapido y gratuito en su nivel basico para dialogos de manga
        return get("gemini.model", "gemini-2.0-flash");
    }

    /**
     * URL del endpoint de Google Cloud Translation.
     * @return URL configurada
     */
    public String getGoogleTranslateUrl() {
        // Endpoint publico de Google Cloud Translation v2
        return get("google.translate.url", "https://translation.googleapis.com/language/translate/v2");
    }

    /**
     * Clave de API de Google Cloud.
     * @return clave configurada o cadena vacia
     */
    public String getGoogleApiKey() {
        // Nunca hardcodeamos credenciales; se leen de properties o entorno
        return get("google.api.key", "");
    }

    /**
     * URL del endpoint de Google Cloud Vision (OCR).
     * @return URL configurada
     */
    public String getGoogleVisionUrl() {
        // Endpoint publico de Google Cloud Vision para anotar imagenes
        return get("google.vision.url", "https://vision.googleapis.com/v1/images:annotate");
    }

    /**
     * Endpoint base del recurso Azure AI Vision (OCR).
     * @return endpoint configurado o cadena vacia si no se definio
     */
    public String getAzureVisionEndpoint() {
        // Azure requiere la URL base del recurso creado por el usuario
        return get("azure.vision.endpoint", "");
    }

    /**
     * Clave de API de Azure AI Vision.
     * @return clave configurada o cadena vacia
     */
    public String getAzureApiKey() {
        // Nunca hardcodeamos credenciales; se leen de properties o entorno
        return get("azure.api.key", "");
    }

    /**
     * Proveedor de OCR activo: flask (local), google o azure.
     * @return identificador del proveedor en minusculas
     */
    public String getOcrProviderName() {
        // Normalizamos para comparar sin ambiguedad
        return get("ocr.provider", "flask").toLowerCase(Locale.ROOT);
    }

    /**
     * Indica si se intenta primero el inpainting remoto via Flask.
     * @return true si el inpainting por Flask esta habilitado
     */
    public boolean isFlaskInpaintingEnabled() {
        // Habilitado por defecto; util para depuracion o entornos sin Flask
        return Boolean.parseBoolean(get("inpainting.flask.enabled", "true"));
    }

    /**
     * Indica si se permite el respaldo de inpainting local (AWT) cuando Flask falla.
     * @return true si el respaldo local esta habilitado
     */
    public boolean isLocalInpaintingFallbackEnabled() {
        // Habilitado por defecto para que la app siga funcionando sin OpenCV
        return Boolean.parseBoolean(get("inpainting.local.fallback", "true"));
    }

    /**
     * Contrasena de demostracion del login local del MVP.
     * @return contrasena configurada en auth.demo.password
     */
    public String getDemoPassword() {
        // Permite cambiar la clave demo mediante config.properties o MANGATL_AUTH_DEMO_PASSWORD
        return get("auth.demo.password", "password123");
    }

    /**
     * Codigo de verificacion de email usado por el flujo local del MVP.
     * @return codigo configurado en auth.verification.code
     */
    public String getVerificationCode() {
        // Codigo por defecto del flujo de registro local
        return get("auth.verification.code", "123456");
    }

    /**
     * Hash PBKDF2 de la contrasena local de acceso configurada desde la interfaz.
     * @return hash almacenado o cadena vacia si aun no se personalizo
     */
    public String getPasswordHash() {
        // Nunca guardamos la contrasena en claro cuando se cambia desde la UI
        return get("auth.password.hash", "");
    }

    /**
     * Indica si el usuario definio una contrasena local personalizada.
     * @return true si existe un hash de contrasena configurado
     */
    public boolean hasCustomPassword() {
        return !getPasswordHash().isEmpty();
    }

    /**
     * Idioma origen por defecto ("ja" o "ko").
     * @return codigo de idioma
     */
    public String getDefaultSourceLanguage() {
        // Japones como idioma inicial mas comun en manga
        return get("language.source", "ja");
    }

    /**
     * Idioma destino por defecto ("es" o "en").
     * @return codigo de idioma
     */
    public String getDefaultTargetLanguage() {
        // Espanol como idioma destino inicial
        return get("language.target", "es");
    }

    /**
     * Busca la raiz del proyecto (carpeta que contiene flask/app.py).
     * @return ruta de la raiz si se encuentra
     */
    public static Optional<Path> findProjectRoot() {
        // Empezamos por el directorio de trabajo actual
        Path current = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        for (int depth = 0; depth < 8 && current != null; depth++) {
            // Verificamos si esta carpeta contiene el microservidor Flask
            if (Files.isRegularFile(current.resolve("flask").resolve("app.py"))) {
                return Optional.of(current);
            }
            current = current.getParent();
        }
        // Si se ejecuta desde un JAR, buscamos desde su ubicacion
        try {
            Path location = Paths.get(AppConfig.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            current = Files.isDirectory(location) ? location : location.getParent();
            for (int depth = 0; depth < 8 && current != null; depth++) {
                if (Files.isRegularFile(current.resolve("flask").resolve("app.py"))) {
                    return Optional.of(current);
                }
                current = current.getParent();
            }
        } catch (Exception e) {
            logger.debug("No se pudo resolver la ubicacion del codigo: {}", e.getMessage());
        }
        return Optional.empty();
    }

    /**
     * Lee un entero de configuracion con manejo seguro de errores.
     * @param key clave de configuracion
     * @param fallback valor por defecto
     * @return entero configurado o el fallback
     */
    private int getInt(String key, int fallback) {
        // Obtenemos el valor como texto
        String value = get(key, null);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            // Registramos el valor invalido y usamos el fallback
            logger.warn("Valor invalido para {}: '{}'; se usa {}", key, value, fallback);
            return fallback;
        }
    }

    /**
     * Comprueba si una cadena es una URL HTTP o HTTPS valida y completa.
     * @param url texto a validar
     * @return true si tiene esquema http/https y host
     */
    public static boolean isValidHttpUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isEmpty()) {
                return false;
            }
            String lower = scheme.toLowerCase(Locale.ROOT);
            return "http".equals(lower) || "https".equals(lower);
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /**
     * Quita una barra final de una URL para evitar dobles barras.
     * @param url URL a normalizar
     * @return URL sin barra final
     */
    public static String stripTrailingSlash(String url) {
        // Mientras termine en barra la recortamos
        String result = url;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
