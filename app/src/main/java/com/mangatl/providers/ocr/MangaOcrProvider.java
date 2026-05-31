package com.mangatl.providers.ocr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mangatl.models.Bubble;
import com.mangatl.services.FlaskClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * MangaOcrProvider implementa OcrProvider usando el microservidor Flask.
 * Esta clase actua como adapter que llama a FlaskClient y convierte la respuesta JSON
 * en objetos Bubble que el resto de la aplicacion pueda consumir.
 */
public class MangaOcrProvider implements OcrProvider {

    // Logger para registrar llamadas y errores en el provider.
    private static final Logger logger = LoggerFactory.getLogger(MangaOcrProvider.class);
    // Cliente que realiza las llamadas HTTP al microservidor Flask.
    private final FlaskClient flaskClient;

    /**
     * Constructor de MangaOcrProvider.
     * @param flaskClient cliente HTTP que se usara para llamar a los endpoints de OCR
     */
    public MangaOcrProvider(FlaskClient flaskClient) {
        // Guardamos la instancia de FlaskClient para reutilizarla en las llamadas.
        this.flaskClient = flaskClient;
    }

    /**
     * Llama al endpoint /ocr/japanese del microservidor Flask y convierte la respuesta JSON
     * en una lista de objetos Bubble. El parseo es intencionalmente simple y tolerante;
     * en el futuro se reemplazara por un parseo con Jackson para mayor robustez.
     * @param imageBase64 la imagen codificada en Base64
     * @return lista de Bubble detectados o lista vacia si ocurre un error
     */
    @Override
    public List<Bubble> detectBubbles(String imageBase64) {
        // Registramos que vamos a solicitar OCR al microservicio.
        logger.info("Solicitando OCR japonés al microservidor Flask");
        // Lista que retornaremos al final del metodo.
        List<Bubble> bubbles = new ArrayList<>();
        try {
            // Llamamos al cliente que hace la solicitud HTTP y obtenemos el JSON crudo como String.
            String response = flaskClient.performJapaneseOcr(imageBase64);
            // Si la respuesta es nula, devolvemos una lista vacía.
            if (response == null) {
                logger.warn("Respuesta nula del microservidor Flask para OCR japonés");
                return bubbles;
            }
            // Parseamos la respuesta JSON con Jackson para obtener un árbol de nodos.
            ObjectMapper mapper = new ObjectMapper();
            JsonNode rootNode = mapper.readTree(response);
            // Obtenemos el array "bubbles" del nodo raíz.
            JsonNode bubblesNode = rootNode.get("bubbles");
            if (bubblesNode == null || !bubblesNode.isArray()) {
                // Si no existe o no es un array, registramos y retornamos lista vacía.
                logger.warn("No se encontro el arreglo 'bubbles' en la respuesta de OCR");
                return bubbles;
            }

            // Iteramos cada elemento del array y construimos objetos Bubble.
            for (JsonNode node : bubblesNode) {
                // Leemos cada campo con comprobaciones de nulos para evitar NPE.
                JsonNode idNode = node.get("id");
                String id = idNode != null ? idNode.asText() : null;
                JsonNode xNode = node.get("x");
                int x = xNode != null ? xNode.asInt() : 0;
                JsonNode yNode = node.get("y");
                int y = yNode != null ? yNode.asInt() : 0;
                JsonNode widthNode = node.get("width");
                int width = widthNode != null ? widthNode.asInt() : 0;
                JsonNode heightNode = node.get("height");
                int height = heightNode != null ? heightNode.asInt() : 0;
                JsonNode textNode = node.get("text");
                String text = textNode != null ? textNode.asText() : null;

                // Creamos el Bubble con los valores extraidos. translatedText empieza en null.
                Bubble bubble = new Bubble(id, x, y, width, height, text, null, false);
                // Agregamos el Bubble a la lista de retorno.
                bubbles.add(bubble);
            }

            // Registramos cuantas burbujas detectamos para facilitar el debug.
            logger.info("Se detectaron {} globos en la respuesta de OCR", bubbles.size());
            return bubbles;
        } catch (Exception e) {
            // En caso de cualquier error, lo registramos y devolvemos una lista vacía.
            logger.error("Error al parsear la respuesta de OCR: {}", e.getMessage(), e);
            return new ArrayList<>();
        }
    }

    // (Se eliminaron métodos auxiliares de parseo por regex; ahora usamos Jackson.)
}

