package com.mangatl.services;

import com.mangatl.config.AppConfig;
import com.mangatl.providers.ocr.AzureVisionProvider;
import com.mangatl.providers.ocr.GoogleVisionProvider;
import com.mangatl.providers.ocr.MangaOcrProvider;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.ocr.PaddleOcrProvider;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * Pruebas de OcrProviderFactory: seleccion del proveedor segun ocr.provider.
 */
class OcrProviderFactoryTest {

    // Cliente Flask de prueba que no se invoca durante la construccion de providers
    private final FlaskClient flaskClient = new FlaskClient("http://127.0.0.1:1", Duration.ofSeconds(1), Duration.ofSeconds(1));

    /**
     * Crea una configuracion con el proveedor OCR indicado.
     * @param provider valor de ocr.provider
     * @return configuracion lista para la fabrica
     */
    private AppConfig configWithProvider(String provider) {
        // Usamos properties en memoria para no depender del archivo del usuario
        Properties props = new Properties();
        props.setProperty("ocr.provider", provider);
        props.setProperty("google.api.key", "clave");
        props.setProperty("azure.api.key", "clave");
        props.setProperty("azure.vision.endpoint", "http://127.0.0.1:1/azure");
        return new AppConfig(props);
    }

    @Test
    void flaskProviderSelectsLocalProviderPerLanguage() {
        // El proveedor por defecto usa el microservidor Flask local
        AppConfig config = configWithProvider("flask");
        OcrProvider ja = OcrProviderFactory.create(config, flaskClient, "JA");
        OcrProvider ko = OcrProviderFactory.create(config, flaskClient, " ko ");
        assertInstanceOf(MangaOcrProvider.class, ja);
        assertInstanceOf(PaddleOcrProvider.class, ko);
        assertEquals("ja", ja.getSupportedLanguage());
        assertEquals("ko", ko.getSupportedLanguage());
    }

    @Test
    void unknownProviderFallsBackToFlask() {
        // Un valor desconocido no debe romper la aplicacion
        AppConfig config = configWithProvider("desconocido");
        assertInstanceOf(MangaOcrProvider.class, OcrProviderFactory.create(config, flaskClient, "ja"));
    }

    @Test
    void googleAndAzureProvidersAreSelectedByConfig() {
        // Google Vision y Azure Vision se crean segun la configuracion
        OcrProvider google = OcrProviderFactory.create(configWithProvider("google"), flaskClient, "ja");
        OcrProvider azure = OcrProviderFactory.create(configWithProvider("azure"), flaskClient, "ko");
        assertInstanceOf(GoogleVisionProvider.class, google);
        assertInstanceOf(AzureVisionProvider.class, azure);
        assertEquals("ja", google.getSupportedLanguage());
        assertEquals("ko", azure.getSupportedLanguage());
    }
}
