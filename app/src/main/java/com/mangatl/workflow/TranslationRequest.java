package com.mangatl.workflow;

/**
 * TranslationRequest representa un bloque de texto que se desea traducir,
 * identificado por un ID estable para mapear la respuesta del proveedor.
 */
public final class TranslationRequest {

    // ID estable del bloque en el documento
    private final String id;
    // Texto original a traducir
    private final String text;

    /**
     * Crea una solicitud de traduccion.
     * @param id identificador estable del bloque
     * @param text texto original
     */
    public TranslationRequest(String id, String text) {
        this.id = id;
        this.text = text == null ? "" : text;
    }

    /**
     * Devuelve el ID estable.
     * @return id del bloque
     */
    public String getId() {
        return id;
    }

    /**
     * Devuelve el texto original.
     * @return texto
     */
    public String getText() {
        return text;
    }
}
