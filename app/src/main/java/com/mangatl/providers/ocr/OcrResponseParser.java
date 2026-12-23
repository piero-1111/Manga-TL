package com.mangatl.providers.ocr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;

import java.util.ArrayList;
import java.util.List;

/**
 * OcrResponseParser convierte la respuesta JSON del microservidor Flask
 * (formato {"bubbles":[{id,text,x,y,width,height}]}) en objetos Bubble.
 * Se comparte entre los providers de OCR locales para no duplicar parseo.
 */
final class OcrResponseParser {

    // ObjectMapper reutilizable de Jackson para leer el arbol JSON
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private OcrResponseParser() {
        // No se instancia
    }

    /**
     * Parsea la respuesta JSON de OCR y construye la lista de globos.
     * @param response cuerpo JSON devuelto por el microservidor Flask
     * @return lista de Bubble detectados
     * @throws OcrException si la respuesta es nula o no tiene el formato esperado
     */
    static List<Bubble> parse(String response) throws OcrException {
        // Una respuesta nula indica que la peticion HTTP no llego a buen puerto
        if (response == null) {
            throw new OcrException("el microservidor Flask no devolvio respuesta para el OCR");
        }
        try {
            // Leemos el arbol JSON completo
            JsonNode rootNode = MAPPER.readTree(response);
            // Localizamos el arreglo "bubbles"
            JsonNode bubblesNode = rootNode.get("bubbles");
            if (bubblesNode == null || !bubblesNode.isArray()) {
                throw new OcrException("la respuesta de OCR no contiene el arreglo 'bubbles'");
            }

            List<Bubble> bubbles = new ArrayList<>();
            for (JsonNode node : bubblesNode) {
                // Extraemos cada campo con comprobaciones de nulos
                String id = textOrNull(node.get("id"));
                int x = intOrDefault(node.get("x"), 0);
                int y = intOrDefault(node.get("y"), 0);
                int width = intOrDefault(node.get("width"), 0);
                int height = intOrDefault(node.get("height"), 0);
                String text = textOrNull(node.get("text"));
                // Creamos el modelo Bubble con la traduccion aun vacia
                bubbles.add(new Bubble(id, x, y, width, height, text, null, false));
            }
            return bubbles;
        } catch (OcrException e) {
            // Propagamos nuestros errores de contrato sin reenvasarlos
            throw e;
        } catch (Exception e) {
            // Cualquier error de parseo se convierte en OcrException
            throw new OcrException("no se pudo parsear la respuesta JSON de OCR: " + e.getMessage(), e);
        }
    }

    /**
     * Convierte un nodo JSON en texto o null si no existe.
     * @param node nodo JSON a leer
     * @return texto del nodo o null
     */
    private static String textOrNull(JsonNode node) {
        // Devolvemos null cuando el campo no esta presente
        return node != null && !node.isNull() ? node.asText() : null;
    }

    /**
     * Lee un entero de un nodo JSON con valor por defecto.
     * @param node nodo JSON a leer
     * @param fallback valor si el nodo es nulo
     * @return entero extraido o fallback
     */
    private static int intOrDefault(JsonNode node, int fallback) {
        // Usamos el fallback cuando el campo no existe
        return node != null ? node.asInt(fallback) : fallback;
    }
}
