package com.mangatl.providers.ocr;

import com.mangatl.models.Bubble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * AzureVisionProvider es un OcrProvider stub para la API de Azure Computer Vision.
 * Implementa la interfaz OcrProvider para mantener el patron Strategy.
 * Actualmente solo almacena la apiKey y devuelve una lista vacía en detectBubbles.
 */
public class AzureVisionProvider implements OcrProvider {

    // Logger para registrar llamadas y mensajes de depuracion.
    private static final Logger logger = LoggerFactory.getLogger(AzureVisionProvider.class);
    // Api key usada para autenticar con Azure Vision (guardada para uso futuro).
    private final String apiKey;

    /**
     * Constructor que recibe la apiKey y la guarda en el atributo.
     * @param apiKey clave de API para Azure Vision
     */
    public AzureVisionProvider(String apiKey) {
        // Guardamos la apiKey para futuras llamadas a la API.
        this.apiKey = apiKey;
    }

    /**
     * Método que debería invocar Azure Vision para detectar globos en la imagen.
     * Actualmente no está implementado: registra un mensaje y devuelve lista vacía.
     * @param imageBase64 imagen codificada en Base64
     * @return lista vacía (implementación pendiente)
     */
    @Override
    public List<Bubble> detectBubbles(String imageBase64) {
        // Registramos que este provider aún no está implementado.
        logger.info("AzureVision OCR no implementado aún");
        // Devolvemos una lista vacía hasta implementar la integración real.
        return new ArrayList<>();
    }
}

