package com.mangatl.config;

/**
 * ServerConfig centraliza la URL base y las rutas del backend FastAPI.
 * La URL se lee de la variable de entorno MANGATL_SERVER_URL para poder
 * cambiar entre entornos sin recompilar la aplicacion.
 */
public final class ServerConfig {

    // Rutas de los endpoints del backend de cuentas y licencias
    public static final String AUTH_REGISTER = "/auth/register";
    public static final String AUTH_LOGIN = "/auth/login";
    public static final String AUTH_VERIFY = "/auth/verify";
    public static final String AUTH_REFRESH = "/auth/refresh";
    public static final String LICENSE_VALIDATE = "/license/validate";
    public static final String PAGES_USAGE = "/pages/usage";

    /**
     * Constructor privado: esta clase solo expone constantes y metodos estaticos.
     */
    private ServerConfig() {
        // No se instancia
    }

    /**
     * Devuelve la URL base del backend eliminando una posible barra final.
     * @return URL base del servidor (por defecto http://127.0.0.1:8000)
     */
    public static String getBaseUrl() {
        // Leemos la variable de entorno o usamos el valor local por defecto
        String value = System.getenv("MANGATL_SERVER_URL");
        if (value == null || value.trim().isEmpty()) {
            value = "http://127.0.0.1:8000";
        }
        // Recortamos espacios y barras finales
        String result = value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    /**
     * Construye la URL completa de un endpoint del backend.
     * @param path ruta relativa (por ejemplo AUTH_LOGIN)
     * @return URL absoluta
     */
    public static String endpoint(String path) {
        // Concatenamos base y ruta asegurando una sola barra intermedia
        return getBaseUrl() + (path.startsWith("/") ? path : "/" + path);
    }
}
