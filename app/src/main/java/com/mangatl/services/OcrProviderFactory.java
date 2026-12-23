package com.mangatl.services;

import com.mangatl.config.AppConfig;
import com.mangatl.providers.ocr.AzureVisionProvider;
import com.mangatl.providers.ocr.GoogleVisionProvider;
import com.mangatl.providers.ocr.MangaOcrProvider;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.ocr.PaddleOcrProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/**
 * OcrProviderFactory construye el OcrProvider adecuado para un idioma segun
 * la configuracion (ocr.provider): Flask local, Google Vision o Azure Vision.
 */
public final class OcrProviderFactory {

    // Logger para registrar el proveedor de OCR elegido
    private static final Logger logger = LoggerFactory.getLogger(OcrProviderFactory.class);

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private OcrProviderFactory() {
        // No se instancia
    }

    /**
     * Crea un proveedor de OCR para el idioma indicado.
     * @param config configuracion de la aplicacion
     * @param flaskClient cliente Flask usado por el proveedor local
     * @param language codigo de idioma ("ja" o "ko")
     * @return proveedor de OCR configurado
     */
    public static OcrProvider create(AppConfig config, FlaskClient flaskClient, String language) {
        // Normalizamos el idioma para decidir el proveedor local
        String lang = language == null ? "ja" : language.trim().toLowerCase(Locale.ROOT);
        // Leemos el proveedor configurado (por defecto flask)
        String providerName = config.getOcrProviderName();
        switch (providerName) {
            case "google":
                // Google Vision usa la misma clave para japones y coreano
                logger.info("OCR {} configurado con Google Vision", lang);
                return new GoogleVisionProvider(config.getGoogleApiKey(), config.getGoogleVisionUrl(), lang);
            case "azure":
                // Azure Vision requiere endpoint y clave del recurso
                logger.info("OCR {} configurado con Azure Vision", lang);
                return new AzureVisionProvider(config.getAzureApiKey(), config.getAzureVisionEndpoint(), lang);
            case "flask":
            default:
                // El microservidor Flask expone un endpoint por idioma
                logger.info("OCR {} configurado con el microservidor Flask local", lang);
                return "ko".equals(lang) ? new PaddleOcrProvider(flaskClient) : new MangaOcrProvider(flaskClient);
        }
    }
}
