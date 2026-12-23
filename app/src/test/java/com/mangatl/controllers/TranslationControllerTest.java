package com.mangatl.controllers;

import com.mangatl.exceptions.InpaintingException;
import com.mangatl.exceptions.OcrException;
import com.mangatl.exceptions.TranslationException;
import com.mangatl.models.Bubble;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.InpaintingService;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas del TranslationController orquestando OCR, inpainting y traduccion.
 */
class TranslationControllerTest {

    /**
     * Crea un controlador con mocks por defecto.
     * @param ja mock de OCR japones
     * @param ko mock de OCR coreano
     * @param translation mock de traduccion
     * @param inpainting mock del servicio de inpainting
     * @return controlador configurado
     */
    private TranslationController controller(OcrProvider ja, OcrProvider ko,
                                             TranslationProvider translation, InpaintingService inpainting) {
        return new TranslationController(ja, ko, translation, null, inpainting);
    }

    @Test
    void processPageSelectsJapaneseProvider() throws Exception {
        // Configuramos el mock japones con un globo
        OcrProvider ja = mock(OcrProvider.class);
        OcrProvider ko = mock(OcrProvider.class);
        TranslationProvider translation = mock(TranslationProvider.class);
        when(ja.detectBubbles("QUJD")).thenReturn(List.of(new Bubble("1", 0, 0, 10, 10, "こんにちは", null, false)));
        when(translation.translate("こんにちは", "ja", "es")).thenReturn("Hola");
        TranslationController controller = controller(ja, ko, translation, mock(InpaintingService.class));

        List<Bubble> result = controller.processPage("QUJD", "ja", "es");
        assertEquals(1, result.size());
        assertEquals("Hola", result.get(0).getTranslatedText());
        verify(ja).detectBubbles("QUJD");
        verify(ko, never()).detectBubbles(anyString());
    }

    @Test
    void processPageSelectsKoreanProvider() throws Exception {
        // Configuramos el mock coreano con un globo
        OcrProvider ja = mock(OcrProvider.class);
        OcrProvider ko = mock(OcrProvider.class);
        TranslationProvider translation = mock(TranslationProvider.class);
        when(ko.detectBubbles("QUJD")).thenReturn(List.of(new Bubble("1", 0, 0, 10, 10, "안녕", null, false)));
        when(translation.translate("안녕", "ko", "en")).thenReturn("Hi");
        TranslationController controller = controller(ja, ko, translation, mock(InpaintingService.class));

        List<Bubble> result = controller.processPage("QUJD", "KO", "en");
        assertEquals(1, result.size());
        assertEquals("Hi", result.get(0).getTranslatedText());
        verify(ko).detectBubbles("QUJD");
        verify(ja, never()).detectBubbles(anyString());
    }

    @Test
    void unsupportedLanguageThrowsTranslationException() {
        // Un idioma no soportado debe reportarse claramente
        TranslationController controller = controller(mock(OcrProvider.class), mock(OcrProvider.class),
                mock(TranslationProvider.class), mock(InpaintingService.class));
        TranslationException error = assertThrows(TranslationException.class,
                () -> controller.processPage("QUJD", "fr", "es"));
        assertTrue(error.getMessage().contains("fr"));
    }

    @Test
    void missingProviderForLanguageThrowsTranslationException() {
        // Si el provider del idioma es null se informa el problema
        TranslationController controller = controller(null, null, mock(TranslationProvider.class), null);
        assertThrows(TranslationException.class, () -> controller.processPage("QUJD", "ja", "es"));
        assertThrows(TranslationException.class, () -> controller.processPage("QUJD", "ko", "es"));
    }

    @Test
    void ocrFailureIsWrappedInTranslationException() throws Exception {
        // Un OcrException del provider se envuelve en TranslationException
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenThrow(new OcrException("motor caido"));
        TranslationController controller = controller(ja, mock(OcrProvider.class),
                mock(TranslationProvider.class), mock(InpaintingService.class));
        TranslationException error = assertThrows(TranslationException.class,
                () -> controller.processPage("QUJD", "ja", "es"));
        assertTrue(error.getMessage().contains("motor caido"));
    }

    @Test
    void processPageReturnsEmptyWhenNoBubblesDetected() throws Exception {
        // Sin globos no se llama a traduccion
        OcrProvider ja = mock(OcrProvider.class);
        TranslationProvider translation = mock(TranslationProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of());
        TranslationController controller = controller(ja, mock(OcrProvider.class), translation, mock(InpaintingService.class));
        assertTrue(controller.processPage("QUJD", "ja", "es").isEmpty());
        verify(translation, never()).translate(anyString(), anyString(), anyString());
    }

    @Test
    void translateBubblesSkipsBlankTextAndPropagatesErrors() throws Exception {
        // Un globo sin texto se conserva con traduccion vacia
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("hola", "ja", "es")).thenReturn("hello");
        when(translation.translate("falla", "ja", "es")).thenThrow(new TranslationException("sin cuota"));
        TranslationController controller = controller(null, null, translation, null);

        Bubble blank = new Bubble("1", 0, 0, 1, 1, "  ", null, false);
        Bubble normal = new Bubble("2", 0, 0, 1, 1, "hola", null, false);
        List<Bubble> result = controller.translateBubbles(List.of(blank, normal), "ja", "es");
        assertEquals(2, result.size());
        assertEquals("", blank.getTranslatedText());
        assertEquals("hello", normal.getTranslatedText());
        // Una lista nula devuelve lista vacia
        assertTrue(controller.translateBubbles(null, "ja", "es").isEmpty());
        // Un fallo del proveedor se propaga
        Bubble failing = new Bubble("3", 0, 0, 1, 1, "falla", null, false);
        assertThrows(TranslationException.class, () -> controller.translateBubbles(List.of(failing), "ja", "es"));
        // Sin proveedor de traduccion se lanza TranslationException
        TranslationController noProvider = controller(null, null, null, null);
        assertThrows(TranslationException.class, () -> noProvider.translateBubbles(List.of(normal), "ja", "es"));
    }

    @Test
    void processImageRunsFullPipelineInOrder() throws Exception {
        // Preparamos mocks para verificar el pipeline completo
        BufferedImage original = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        BufferedImage cleaned = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        Bubble bubble = new Bubble("1", 1, 2, 10, 10, "こんにちは", null, false);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of(bubble));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("こんにちは", "ja", "es")).thenReturn("Hola");
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(eq(original), anyList())).thenReturn(cleaned);
        TranslationController controller = controller(ja, mock(OcrProvider.class), translation, inpainting);

        Page page = controller.processImage(original, "ja", "es");
        // La pagina procesada conserva original, usa la limpia y contiene globos traducidos
        assertSame(original, page.getOriginalImage());
        assertSame(cleaned, page.getCleanedImage());
        assertEquals(1, page.getBubbles().size());
        assertEquals("Hola", page.getBubbles().get(0).getTranslatedText());
        assertEquals(PageState.APPROVED, page.getState());
        verify(inpainting).eraseText(eq(original), anyList());
        verify(translation).translate("こんにちは", "ja", "es");
    }

    @Test
    void processImageSkipsInpaintingWhenNoBubbles() throws Exception {
        // Sin globos no se invoca el inpainting y la imagen limpia es la original
        BufferedImage original = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of());
        InpaintingService inpainting = mock(InpaintingService.class);
        TranslationController controller = controller(ja, mock(OcrProvider.class),
                mock(TranslationProvider.class), inpainting);
        Page page = controller.processImage(original, "ja", "es");
        assertSame(original, page.getCleanedImage());
        assertTrue(page.getBubbles().isEmpty());
        verify(inpainting, never()).eraseText(any(), anyList());
    }

    @Test
    void processImagePropagatesInpaintingFailureAndRejectsNullImage() throws Exception {
        // Un fallo de inpainting se convierte en TranslationException
        BufferedImage original = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of(new Bubble("1", 0, 0, 2, 2, "x", null, false)));
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(any(), anyList())).thenThrow(new InpaintingException("sin metodo"));
        TranslationController controller = controller(ja, mock(OcrProvider.class),
                mock(TranslationProvider.class), inpainting);
        TranslationException error = assertThrows(TranslationException.class,
                () -> controller.processImage(original, "ja", "es"));
        assertTrue(error.getMessage().contains("inpainting"));
        // Imagen nula
        assertThrows(TranslationException.class, () -> controller.processImage(null, "ja", "es"));
    }

    @Test
    void constructorCompatibilityAndGetterWork() {
        // El constructor de 3 argumentos sigue funcionando y expone el FlaskClient
        OcrProvider ja = mock(OcrProvider.class);
        TranslationProvider translation = mock(TranslationProvider.class);
        FlaskClient flaskClient = mock(FlaskClient.class);
        TranslationController controller = new TranslationController(ja, translation, flaskClient);
        assertSame(flaskClient, controller.getFlaskClient());
        assertNotNull(controller);
    }
}
