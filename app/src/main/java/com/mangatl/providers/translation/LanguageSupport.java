package com.mangatl.providers.translation;

import java.util.Locale;

/**
 * LanguageSupport concentra la conversion entre codigos de idioma internos
 * ("ja", "ko", "es", "en") y los formatos que esperan los proveedores externos.
 */
final class LanguageSupport {

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private LanguageSupport() {
        // No se instancia
    }

    /**
     * Devuelve el nombre en ingles del idioma para usar en prompts de IA.
     * @param code codigo de idioma ("ja", "ko", "es", "en")
     * @return nombre legible del idioma
     */
    static String englishName(String code) {
        // Normalizamos el codigo para comparar sin importar mayusculas
        String normalized = normalize(code);
        switch (normalized) {
            case "ja":
                return "Japanese";
            case "ko":
                return "Korean";
            case "es":
                return "Spanish";
            case "en":
                return "English";
            default:
                // Si no lo conocemos devolvemos el propio codigo como pista
                return code != null ? code : "unknown";
        }
    }

    /**
     * Convierte un codigo interno al codigo que espera DeepL.
     * @param code codigo de idioma interno
     * @return codigo de DeepL en mayusculas (JA, KO, ES, EN)
     */
    static String deepLCode(String code) {
        // DeepL usa codigos ISO en mayusculas
        return normalize(code).toUpperCase(Locale.ROOT);
    }

    /**
     * Normaliza un codigo de idioma a minusculas y sin espacios.
     * @param code codigo de entrada
     * @return codigo normalizado
     */
    static String normalize(String code) {
        // Evitamos NullPointerException y espacios accidentales
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }
}
