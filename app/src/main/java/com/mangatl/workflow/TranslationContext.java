package com.mangatl.workflow;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TranslationContext agrupa el contexto limitado de pagina, idiomas y glosario
 * que puede recibir un proveedor de traduccion contextual opcional.
 */
public final class TranslationContext {

    // Idiomas de origen y destino
    private final String sourceLanguage;
    private final String targetLanguage;
    // Contexto textual limitado (por ejemplo resumen del capitulo o notas)
    private final String pageContext;
    // Glosario del proyecto: termino original -> traduccion preferida
    private final Map<String, String> glossary;

    /**
     * Crea un contexto de traduccion.
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param pageContext contexto limitado (puede ser vacio)
     * @param glossary glosario del proyecto (puede ser null)
     */
    public TranslationContext(String sourceLanguage, String targetLanguage,
                              String pageContext, Map<String, String> glossary) {
        this.sourceLanguage = sourceLanguage == null ? "" : sourceLanguage;
        this.targetLanguage = targetLanguage == null ? "" : targetLanguage;
        this.pageContext = pageContext == null ? "" : pageContext.trim();
        Map<String, String> copy = new LinkedHashMap<>();
        if (glossary != null) {
            for (Map.Entry<String, String> entry : glossary.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().trim().isEmpty()) {
                    copy.put(entry.getKey().trim(), entry.getValue() == null ? "" : entry.getValue().trim());
                }
            }
        }
        this.glossary = Collections.unmodifiableMap(copy);
    }

    /**
     * Crea un contexto sin notas adicionales.
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param glossary glosario del proyecto
     */
    public TranslationContext(String sourceLanguage, String targetLanguage, Map<String, String> glossary) {
        this(sourceLanguage, targetLanguage, "", glossary);
    }

    /**
     * Devuelve el idioma origen.
     * @return codigo de idioma
     */
    public String getSourceLanguage() {
        return sourceLanguage;
    }

    /**
     * Devuelve el idioma destino.
     * @return codigo de idioma
     */
    public String getTargetLanguage() {
        return targetLanguage;
    }

    /**
     * Devuelve el contexto textual limitado.
     * @return contexto o cadena vacia
     */
    public String getPageContext() {
        return pageContext;
    }

    /**
     * Devuelve una copia inmutable del glosario.
     * @return glosario
     */
    public Map<String, String> getGlossary() {
        return glossary;
    }

    /**
     * Construye un texto legible con el glosario para prompts de proveedores.
     * @return lineas "original = traduccion"
     */
    public String glossaryAsText() {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : glossary.entrySet()) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(entry.getKey()).append(" = ").append(entry.getValue());
        }
        return builder.toString();
    }
}
