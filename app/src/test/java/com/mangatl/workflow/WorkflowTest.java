package com.mangatl.workflow;

import com.mangatl.exceptions.TranslationException;
import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.Page;
import com.mangatl.models.TextStyle;
import com.mangatl.models.WorkflowStage;
import com.mangatl.providers.translation.TranslationProvider;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas de los componentes de flujo: deteccion de incidencias, procesamiento
 * por lotes cancelable y traduccion contextual atomica por IDs estables.
 */
class WorkflowTest {

    private Page page(int index) {
        return new Page(index, new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB));
    }

    @Test
    void issueDetectorFindsUntranslatedAndOverflowAndSkipsHiddenOrIgnored() {
        Page page = page(2);
        Bubble untranslated = new Bubble("b1", 0, 0, 80, 40, "origen", "  ", false);
        Bubble overflow = new Bubble("b2", 0, 0, 12, 8, "origen",
                "Este texto es demasiado largo para una caja tan pequena", false);
        overflow.getStyle().setFontSize(18);
        Bubble fine = new Bubble("b3", 0, 0, 120, 60, "origen", "Hola", false);
        Bubble hidden = new Bubble("b4", 0, 0, 10, 10, "origen", "", false);
        hidden.setVisible(false);
        Bubble ignored = new Bubble("b5", 0, 0, 10, 10, "origen", "", false);
        ignored.setState(BlockState.IGNORED);
        page.setBubbles(List.of(untranslated, overflow, fine, hidden, ignored));

        List<PageIssue> issues = IssueDetector.detect(page);
        assertEquals(2, issues.size());
        assertEquals(PageIssue.Type.UNTRANSLATED, issues.get(0).getType());
        assertEquals(2, issues.get(0).getPageIndex());
        assertEquals("b1", issues.get(0).getBlockId());
        assertEquals(PageIssue.Type.OVERFLOW, issues.get(1).getType());
        assertEquals("b2", issues.get(1).getBlockId());
        assertTrue(issues.get(0).toString().contains("P3"));
        assertTrue(IssueDetector.detect(null).isEmpty());
    }

    @Test
    void overflowCheckHandlesEmptyAndDegenerateBoxes() {
        assertFalse(IssueDetector.overflows(null, 10, 10, new TextStyle()));
        assertFalse(IssueDetector.overflows("   ", 10, 10, new TextStyle()));
        assertFalse(IssueDetector.overflows("texto", 0, 10, new TextStyle()));
        assertFalse(IssueDetector.overflows("Hola", 100, 50, null));
        assertTrue(IssueDetector.overflows("Una frase extremadamente larga que no cabe",
                6, 4, new TextStyle()));
    }

    @Test
    void bulkProcessorRunsSequentiallyAndContinuesAfterFailure() {
        List<Page> pages = List.of(page(0), page(1), page(2));
        List<Integer> processed = new ArrayList<>();
        List<Integer> started = new ArrayList<>();
        List<Integer> finished = new ArrayList<>();
        BulkProcessor.Listener listener = new BulkProcessor.Listener() {
            @Override
            public void onPageStarted(Page page, int position, int total) {
                started.add(page.getIndex());
                assertEquals(3, total);
            }

            @Override
            public void onPageFinished(Page page, int position, int total, Exception error) {
                finished.add(page.getIndex());
            }
        };
        BulkProcessor.Result result = BulkProcessor.process(pages, page -> {
            if (page.getIndex() == 1) {
                throw new IllegalStateException("fallo de prueba");
            }
            processed.add(page.getIndex());
        }, null, listener);
        assertEquals(List.of(0, 2), processed);
        assertEquals(List.of(0, 1, 2), started);
        assertEquals(List.of(0, 1, 2), finished);
        assertEquals(2, result.getSucceeded().size());
        assertFalse(result.isCancelled());
        assertEquals(1, result.getErrors().size());
        assertEquals("fallo de prueba", result.getErrors().get(1));
        // La pagina fallida queda marcada con estado ERROR y nota
        Page failed = pages.get(1);
        assertEquals(WorkflowStage.ERROR.name(), failed.getMetadata().getState());
        assertEquals("fallo de prueba", failed.getMetadata().getNote());
        assertTrue(failed.getMetadata().getTimestamp() > 0);
        // Las paginas exitosas no se marcan como error
        assertFalse(WorkflowStage.ERROR.name().equals(pages.get(0).getMetadata().getState()));
    }

    @Test
    void bulkProcessorUsesExceptionTypeWhenMessageIsBlank() {
        Page page = page(0);
        BulkProcessor.Result result = BulkProcessor.process(List.of(page), p -> {
            throw new IllegalStateException();
        }, null, null);
        assertEquals("IllegalStateException", result.getErrors().get(0));
    }

    @Test
    void bulkProcessorHonorsCancellationBetweenPages() {
        List<Page> pages = List.of(page(0), page(1), page(2));
        CancellationToken token = new CancellationToken();
        AtomicInteger count = new AtomicInteger();
        BulkProcessor.Result result = BulkProcessor.process(pages, page -> {
            count.incrementAndGet();
            assertFalse(token.isCancelled());
            // Cancelamos mientras se procesa la primera pagina
            token.cancel();
        }, token, null);
        assertTrue(result.isCancelled());
        assertEquals(1, count.get());
        assertEquals(1, result.getSucceeded().size());
        assertEquals(2, pages.size() - result.getSucceeded().size());
    }

    @Test
    void bulkProcessorCancelledBeforeStartProcessesNothing() {
        CancellationToken token = new CancellationToken();
        token.cancel();
        assertTrue(token.isCancelled());
        AtomicInteger count = new AtomicInteger();
        BulkProcessor.Result result = BulkProcessor.process(List.of(page(0), page(1)), p -> count.incrementAndGet(),
                token, null);
        assertTrue(result.isCancelled());
        assertEquals(0, count.get());
        assertTrue(result.getSucceeded().isEmpty());
    }

    @Test
    void bulkProcessorHandlesNullArgumentsAndSkipsNullPages() {
        AtomicInteger count = new AtomicInteger();
        assertTrue(BulkProcessor.process(null, p -> count.incrementAndGet(), null, null)
                .getSucceeded().isEmpty());
        assertTrue(BulkProcessor.process(List.of(page(0)), null, null, null)
                .getSucceeded().isEmpty());
        List<Page> withNull = new ArrayList<>();
        withNull.add(null);
        withNull.add(page(0));
        BulkProcessor.Result result = BulkProcessor.process(withNull, p -> count.incrementAndGet(), null, null);
        assertEquals(1, count.get());
        assertEquals(1, result.getSucceeded().size());
    }

    @Test
    void contextualServiceUsesGlossaryWithoutCallingProvider() throws Exception {
        TranslationProvider provider = mock(TranslationProvider.class);
        Map<String, String> glossary = new LinkedHashMap<>();
        glossary.put("kage", "sombra");
        TranslationContext context = new TranslationContext("ja", "es", "contexto", glossary);
        List<TranslationRequest> requests = List.of(
                new TranslationRequest("b1", "kage"),
                new TranslationRequest("b2", "   "));
        Map<String, String> result = ContextualTranslationService.translate(requests, context, provider);
        assertEquals("sombra", result.get("b1"));
        assertEquals("", result.get("b2"));
        verify(provider, never()).translate(anyString(), anyString(), anyString());
        verify(provider, never()).translateWithContext(anyString(), anyString(), anyString(), anyString(), anyMap());
    }

    @Test
    void contextualServiceCallsClassicProviderWithContextAndGlossary() throws Exception {
        TranslationProvider provider = mock(TranslationProvider.class);
        Map<String, String> glossary = Map.of("kage", "sombra");
        when(provider.translateWithContext("hokage", "ja", "es", "capitulo 1", glossary))
                .thenReturn("lider");
        TranslationContext context = new TranslationContext("ja", "es", "capitulo 1", glossary);
        Map<String, String> result = ContextualTranslationService.translate(
                List.of(new TranslationRequest("b1", "hokage")), context, provider);
        assertEquals("lider", result.get("b1"));
        verify(provider).translateWithContext("hokage", "ja", "es", "capitulo 1", glossary);
    }

    @Test
    void contextualServiceUsesBatchProviderAndValidatesAllIds() throws Exception {
        class BatchProvider implements TranslationProvider, ContextualTranslationProvider {
            List<TranslationRequest> received;
            TranslationContext receivedContext;

            @Override
            public String translate(String text, String sourceLanguage, String targetLanguage) {
                throw new UnsupportedOperationException("no se usa");
            }

            @Override
            public boolean requiresApiKey() {
                return false;
            }

            @Override
            public Map<String, String> translateBatch(List<TranslationRequest> requests,
                                                      TranslationContext context) {
                this.received = new ArrayList<>(requests);
                this.receivedContext = context;
                Map<String, String> mapped = new LinkedHashMap<>();
                for (TranslationRequest request : requests) {
                    mapped.put(request.getId(), "T:" + request.getText());
                }
                return mapped;
            }
        }
        BatchProvider provider = new BatchProvider();
        Map<String, String> glossary = Map.of("g", "glosario");
        TranslationContext context = new TranslationContext("ko", "en", "nota", glossary);
        Map<String, String> result = ContextualTranslationService.translate(List.of(
                new TranslationRequest("a", "uno"),
                new TranslationRequest("b", "g"),
                new TranslationRequest("c", "dos")), context, provider);
        assertEquals(3, result.size());
        assertEquals("T:uno", result.get("a"));
        assertEquals("glosario", result.get("b"));
        assertEquals("T:dos", result.get("c"));
        // El glosario exacto no llega al lote del proveedor
        assertEquals(2, provider.received.size());
        assertEquals("nota", provider.receivedContext.getPageContext());
        assertEquals("glosario", provider.receivedContext.getGlossary().get("g"));
    }

    @Test
    void contextualServiceRejectsMissingOrNullTranslations() throws Exception {
        class IncompleteBatch implements TranslationProvider, ContextualTranslationProvider {
            @Override
            public String translate(String text, String sourceLanguage, String targetLanguage) {
                return "";
            }

            @Override
            public boolean requiresApiKey() {
                return false;
            }

            @Override
            public Map<String, String> translateBatch(List<TranslationRequest> requests,
                                                      TranslationContext context) {
                return Map.of("only-one", "x");
            }
        }
        TranslationException missing = assertThrows(TranslationException.class,
                () -> ContextualTranslationService.translate(
                        List.of(new TranslationRequest("a", "uno")), null, new IncompleteBatch()));
        assertTrue(missing.getMessage().contains("a"));

        TranslationProvider nullReturning = mock(TranslationProvider.class);
        when(nullReturning.translateWithContext(anyString(), anyString(), anyString(), anyString(), anyMap()))
                .thenReturn(null);
        assertThrows(TranslationException.class, () -> ContextualTranslationService.translate(
                List.of(new TranslationRequest("x", "uno")), null, nullReturning));
        assertThrows(TranslationException.class, () -> ContextualTranslationService.translate(
                List.of(new TranslationRequest("x", "uno")), null, null));
        assertTrue(ContextualTranslationService.translate(null, null, nullReturning).isEmpty());
    }

    @Test
    void requestAndContextExposeSafeValues() {
        TranslationRequest request = new TranslationRequest("id-1", "texto");
        assertEquals("id-1", request.getId());
        assertEquals("texto", request.getText());
        TranslationContext context = new TranslationContext(null, null, null, null);
        assertEquals("", context.getSourceLanguage());
        assertEquals("", context.getTargetLanguage());
        assertEquals("", context.getPageContext());
        assertNotNull(context.getGlossary());
        assertTrue(context.getGlossary().isEmpty());
    }
}
