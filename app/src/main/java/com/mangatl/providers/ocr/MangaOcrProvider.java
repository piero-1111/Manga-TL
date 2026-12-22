package com.mangatl.providers.ocr;

import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;
import com.mangatl.services.FlaskClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * MangaOcrProvider implementa OcrProvider usando el microservidor Flask
 * (endpoint /ocr/japanese con manga-ocr). Es el provider por defecto para japones.
 */
public class MangaOcrProvider implements OcrProvider {

    // Logger para registrar llamadas y errores en el provider
    private static final Logger logger = LoggerFactory.getLogger(MangaOcrProvider.class);
    // Cliente que realiza las llamadas HTTP al microservidor Flask
    private final FlaskClient flaskClient;

    /**
     * Constructor de MangaOcrProvider.
     * @param flaskClient cliente HTTP que se usara para llamar al endpoint de OCR japones
     */
    public MangaOcrProvider(FlaskClient flaskClient) {
        // Guardamos la instancia de FlaskClient para reutilizarla en las llamadas
        this.flaskClient = flaskClient;
    }

    /**
     * Llama al endpoint /ocr/japanese del microservidor Flask y convierte la respuesta
     * JSON en una lista de objetos Bubble.
     * @param imageBase64 la imagen codificada en Base64
     * @return lista de Bubble detectados
     * @throws OcrException si el microservidor falla o devuelve una respuesta invalida
     */
    @Override
    public List<Bubble> detectBubbles(String imageBase64) throws OcrException {
        // Registramos que vamos a solicitar OCR japones al microservicio
        logger.info("Solicitando OCR japones al microservidor Flask");
        // Validamos que el cliente exista antes de usarlo
        if (flaskClient == null) {
            throw new OcrException("FlaskClient no configurado para MangaOcrProvider");
        }
        // Llamamos al cliente que hace la solicitud HTTP y devuelve el JSON crudo
        String response = flaskClient.performJapaneseOcr(imageBase64);
        // Si no hubo respuesta incluimos el detalle del error de Flask
        if (response == null) {
            String detail = flaskClient.getLastError();
            throw new OcrException("fallo el OCR japones en Flask"
                    + (detail != null ? ": " + detail : ": sin respuesta del microservidor"));
        }
        // Parseamos la respuesta con el parser compartido
        List<Bubble> bubbles = OcrResponseParser.parse(response);
        // Registramos cuantos globos se detectaron para facilitar el debug
        logger.info("Se detectaron {} globos en la respuesta de OCR japones", bubbles.size());
        return bubbles;
    }

    /**
     * Devuelve el idioma soportado por este provider.
     * @return "ja"
     */
    @Override
    public String getSupportedLanguage() {
        // Este provider esta especializado en japones
        return "ja";
    }
}
