package com.mangatl.workflow;

import com.mangatl.controllers.TranslationController;
import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.models.WorkflowStage;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.InpaintingService;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pruebas de integracion del procesamiento por lotes con OCR, inpainting y
 * traduccion reales del TranslationController sobre muchas paginas.
 */
class BulkProcessingIntegrationTest {

    /**
     * Crea un controlador con mocks que responden de forma determinista.
     * @param ocr OCR mock configurado
     * @param translation proveedor de traduccion mock
     * @return controlador listo para procesar
     */
    private TranslationController controller(OcrProvider ocr, TranslationProvider translation) throws Exception {
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(any(BufferedImage.class), anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        return new TranslationController(ocr, mock(OcrProvider.class), translation, null, inpainting);
    }

    /**
     * Crea una lista de paginas pequenas sin procesar.
     * @param count cantidad de paginas
     * @return paginas pendientes
     */
    private List<Page> pages(int count) {
        List<Page> pages = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            pages.add(new Page(i, new BufferedImage(12, 12, BufferedImage.TYPE_INT_RGB)));
        }
        return pages;
    }

    @Test
    void bulkProcessingContinuesAfterFailureAcrossManyPages() throws Exception {
        // 30 paginas; la cuarta falla en OCR y el resto debe procesarse igualmente
        List<Page> pages = pages(30);
        AtomicInteger ocrCalls = new AtomicInteger();
        OcrProvider ocr = mock(OcrProvider.class);
        when(ocr.detectBubbles(anyString())).thenAnswer(invocation -> {
            if (ocrCalls.incrementAndGet() == 4) {
                throw new OcrException("fallo pagina 4");
            }
            return List.of(new Bubble("b1", 1, 1, 8, 8, "jp", null, false));
        });
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("jp", "ja", "es")).thenReturn("Hola");
        when(translation.translateWithContext(anyString(), anyString(), anyString(),
                anyString(), anyMap())).thenReturn("Hola");
        TranslationController controller = controller(ocr, translation);

        List<Page> processed = new ArrayList<>();
        List<Integer> succeededIndexes = new ArrayList<>();
        BulkProcessor.Result result = BulkProcessor.process(pages, page -> {
            Page translated = controller.reprocessPage(page, "ja", "es");
            processed.add(translated);
        }, null, new BulkProcessor.Listener() {
            @Override
            public void onPageFinished(Page page, int position, int total, Exception error) {
                if (error == null) {
                    succeededIndexes.add(page.getIndex());
                }
            }
        });
        assertFalse(result.isCancelled());
        assertEquals(29, result.getSucceeded().size());
        assertEquals(29, processed.size());
        assertEquals(30, ocrCalls.get());
        assertEquals(1, result.getErrors().size());
        assertTrue(result.getErrors().get(3).contains("fallo pagina 4"));
        assertEquals(0, succeededIndexes.stream().filter(index -> index == 3).count());
        assertEquals(29, succeededIndexes.size());

        // La pagina fallida queda marcada con estado ERROR y nota sin tocar su contenido
        Page failed = pages.get(3);
        assertEquals(WorkflowStage.ERROR.name(), failed.getMetadata().getState());
        assertTrue(failed.getMetadata().getNote().contains("fallo pagina 4"));
        assertTrue(failed.getBubbles().isEmpty());
        assertTrue(failed.getMetadata().getTimestamp() > 0);

        // Las paginas procesadas contienen su traduccion y la original permanece
        for (Page page : processed) {
            assertEquals(1, page.getBubbles().size());
            assertEquals("Hola", page.getBubbles().get(0).getTranslatedText());
            // El reproceso conserva el estado de pagina original (PENDING)
            assertEquals(PageState.PENDING, page.getState());
            assertNotNull(page.getOriginalImage());
        }
        for (int i = 0; i < pages.size(); i++) {
            if (i != 3) {
                Page original = pages.get(i);
                assertEquals(PageState.PENDING, original.getState());
                assertTrue(original.getBubbles().isEmpty());
                assertTrue(original.getCleanedImage() == null);
            }
        }
    }

    @Test
    void bulkProcessingStopsBetweenPagesOnCancellation() throws Exception {
        // Cancelacion tras la quinta pagina: no se procesan mas paginas
        List<Page> pages = pages(20);
        OcrProvider ocr = mock(OcrProvider.class);
        when(ocr.detectBubbles(anyString()))
                .thenReturn(List.of(new Bubble("b1", 1, 1, 8, 8, "jp", null, false)));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("jp", "ja", "es")).thenReturn("Hola");
        when(translation.translateWithContext(anyString(), anyString(), anyString(),
                anyString(), anyMap())).thenReturn("Hola");
        TranslationController controller = controller(ocr, translation);
        CancellationToken token = new CancellationToken();
        List<Page> processed = new ArrayList<>();

        BulkProcessor.Result result = BulkProcessor.process(pages, page -> {
            processed.add(controller.reprocessPage(page, "ja", "es"));
            if (processed.size() == 5) {
                token.cancel();
            }
        }, token, null);
        assertTrue(result.isCancelled());
        assertEquals(5, processed.size());
        assertEquals(5, result.getSucceeded().size());
        assertTrue(result.getErrors().isEmpty());
        // Las paginas restantes siguen pendientes y sin globos
        for (int i = 5; i < pages.size(); i++) {
            assertEquals(PageState.PENDING, pages.get(i).getState());
            assertTrue(pages.get(i).getBubbles().isEmpty());
        }
    }
}
