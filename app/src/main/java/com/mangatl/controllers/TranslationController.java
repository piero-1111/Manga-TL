package com.mangatl.controllers;

import com.mangatl.models.Bubble;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.FlaskClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * TranslationController coordina el flujo de traducción de una página.
 * Recibe un OcrProvider para detectar globos, un TranslationProvider para traducir
 * y un FlaskClient para posibles llamadas auxiliares al backend. Implementa
 * el pipeline: OCR -> Traducción por cada Bubble.
 */
public class TranslationController {

    // Logger para registrar eventos y errores de procesamiento.
    private static final Logger logger = LoggerFactory.getLogger(TranslationController.class);
    // Provider de OCR que detecta los globos y el texto original.
    private final OcrProvider ocrProvider;
    // Provider de traducción que convierte el texto original al idioma destino.
    private final TranslationProvider translationProvider;
    // Cliente Flask para operaciones auxiliares con el microservidor.
    private final FlaskClient flaskClient;

    /**
     * Constructor de TranslationController.
     * @param ocrProvider proveedor de OCR que detecta globos en la imagen
     * @param translationProvider proveedor de traducción que traduce texto entre idiomas
     * @param flaskClient cliente HTTP para comunicarse con el microservidor Flask
     */
    public TranslationController(OcrProvider ocrProvider, TranslationProvider translationProvider, FlaskClient flaskClient) {
        // Guardamos las dependencias inyectadas para usarlas en processPage.
        this.ocrProvider = ocrProvider;
        this.translationProvider = translationProvider;
        this.flaskClient = flaskClient;
    }

    /**
     * processPage ejecuta el flujo de OCR y traducción sobre una imagen codificada en Base64.
     * 1) Detecta globos con OCR
     * 2) Traduce cada globo con el TranslationProvider
     * 3) Devuelve la lista de Bubble con translatedText rellenado
     * @param imageBase64 imagen codificada en Base64 de la página
     * @param sourceLanguage idioma origen "ja" o "ko"
     * @param targetLanguage idioma destino "es" o "en"
     * @return lista de Bubble con las traducciones aplicadas, o lista vacía en caso de error
     */
    public List<Bubble> processPage(String imageBase64, String sourceLanguage, String targetLanguage) {
        // Lista que retornaremos al final del proceso.
        List<Bubble> result = new ArrayList<>();
        try {
            // Llamamos al OCR provider para detectar los globos en la imagen.
            List<Bubble> bubbles = ocrProvider.detectBubbles(imageBase64);
            // Si no hay globos detectados, registramos y devolvemos lista vacía.
            if (bubbles == null || bubbles.isEmpty()) {
                logger.warn("No se detectaron globos en la imagen proporcionada");
                return result;
            }

            // Para cada Bubble detectado, solicitamos la traducción del texto original.
            for (Bubble bubble : bubbles) {
                // Obtenemos el texto original que sale del OCR.
                String original = bubble.getOriginalText();
                // Llamamos al proveedor de traducción para obtener el texto en el idioma destino.
                String translated = translationProvider.translate(original, sourceLanguage, targetLanguage);
                // Guardamos la traducción en el modelo Bubble.
                bubble.setTranslatedText(translated);
                // Añadimos el bubble al resultado final.
                result.add(bubble);
            }

            // Registramos éxito del proceso indicando cuántas burbujas se procesaron.
            logger.info("Proceso de traducción completado: {} globos procesados", result.size());
            return result;
        } catch (Exception e) {
            // Ante cualquier excepción registramos el error y devolvemos lista vacía.
            logger.error("Error al procesar la página para traducción: {}", e.getMessage(), e);
            return new ArrayList<>();
        }
    }
}

