package com.mangatl.providers.ocr;

import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;
import com.mangatl.services.FlaskClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * PaddleOcrProvider implementa OcrProvider usando el microservidor Flask
 * (endpoint /ocr/korean con PaddleOCR). Es el provider para coreano.
 */
public class PaddleOcrProvider implements OcrProvider {

    // Logger para registrar llamadas y errores en el provider
    private static final Logger logger = LoggerFactory.getLogger(PaddleOcrProvider.class);
    // Cliente que realiza las llamadas HTTP al microservidor Flask
    private final FlaskClient flaskClient;

    /**
     * Constructor de PaddleOcrProvider.
     * @param flaskClient cliente HTTP que se usara para llamar al endpoint de OCR coreano
     */
    public PaddleOcrProvider(FlaskClient flaskClient) {
        // Guardamos la instancia de FlaskClient para reutilizarla en las llamadas
        this.flaskClient = flaskClient;
    }

    /**
     * Llama al endpoint /ocr/korean del microservidor Flask y convierte la respuesta
     * JSON en una lista de objetos Bubble.
     * @param imageBase64 la imagen codificada en Base64
     * @return lista de Bubble detectados
     * @throws OcrException si el microservidor falla o devuelve una respuesta invalida
     */
    @Override
    public List<Bubble> detectBubbles(String imageBase64) throws OcrException {
        // Registramos que vamos a solicitar OCR coreano al microservicio
        logger.info("Solicitando OCR coreano al microservidor Flask");
        // Validamos que el cliente exista antes de usarlo
        if (flaskClient == null) {
            throw new OcrException("FlaskClient no configurado para PaddleOcrProvider");
        }
        // Llamamos al cliente que hace la solicitud HTTP y devuelve el JSON crudo
        String response = flaskClient.performKoreanOcr(imageBase64);
        // Si no hubo respuesta incluimos el detalle del error de Flask
        if (response == null) {
            String detail = flaskClient.getLastError();
            throw new OcrException("fallo el OCR coreano en Flask"
                    + (detail != null ? ": " + detail : ": sin respuesta del microservidor"));
        }
        // Parseamos la respuesta con el parser compartido
        List<Bubble> bubbles = OcrResponseParser.parse(response);
        // Registramos cuantos globos se detectaron para facilitar el debug
        logger.info("Se detectaron {} globos en la respuesta de OCR coreano", bubbles.size());
        return bubbles;
    }

    /**
     * Devuelve el idioma soportado por este provider.
     * @return "ko"
     */
    @Override
    public String getSupportedLanguage() {
        // Este provider esta especializado en coreano
        return "ko";
    }
}
