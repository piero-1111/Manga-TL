package com.mangatl.controllers;

import com.mangatl.exceptions.InpaintingException;
import com.mangatl.exceptions.OcrException;
import com.mangatl.exceptions.TranslationException;
import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Layer;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.models.Region;
import com.mangatl.models.WorkflowStage;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.InpaintingService;
import com.mangatl.workflow.ReprocessResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas del flujo editorial de TranslationController: reprocesamiento
 * protegido, traduccion contextual por bloque, limpieza no destructiva con
 * mascaras y borrador, restauracion de original y seleccion manual.
 */
class TranslationControllerWorkflowTest {

    /**
     * Crea una imagen solida de prueba.
     * @param width ancho
     * @param height alto
     * @param color color de relleno
     * @return imagen RGB
     */
    private BufferedImage solid(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(color);
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        return image;
    }

    /**
     * Crea una copia independiente de una imagen RGB.
     * @param source imagen origen
     * @return copia RGB
     */
    private BufferedImage copyImage(BufferedImage source) {
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = copy.createGraphics();
        try {
            g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }
        return copy;
    }

    /**
     * Construye un controlador con las dependencias indicadas.
     * @param ja OCR japones
     * @param translation proveedor de traduccion
     * @param inpainting servicio de inpainting
     * @return controlador
     */
    private TranslationController controller(OcrProvider ja, TranslationProvider translation,
                                             InpaintingService inpainting) {
        return new TranslationController(ja, mock(OcrProvider.class), translation, null, inpainting);
    }

    /**
     * Busca un globo por identificador dentro de una pagina.
     * @param page pagina a inspeccionar
     * @param id identificador buscado
     * @return globo encontrado o null
     */
    private Bubble findBubble(Page page, String id) {
        for (Bubble bubble : page.getBubbles()) {
            if (id.equals(bubble.getId())) {
                return bubble;
            }
        }
        return null;
    }

    /**
     * Busca el primer globo manual de una pagina.
     * @param page pagina a inspeccionar
     * @return globo manual o null
     */
    private Bubble findManualBubble(Page page) {
        for (Bubble bubble : page.getBubbles()) {
            if (bubble.isManual()) {
                return bubble;
            }
        }
        return null;
    }

    @Test
    void processImageMarksTranslatedStatesAndSyncsDocument() throws Exception {
        // Pipeline completo con un globo traducido
        BufferedImage original = solid(20, 20, Color.BLUE);
        BufferedImage cleaned = solid(20, 20, Color.WHITE);
        Bubble bubble = new Bubble("b1", 1, 2, 10, 8, "jp", null, false);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of(bubble));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("jp", "ja", "es")).thenReturn("Hola");
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(eq(original), anyList())).thenReturn(cleaned);
        TranslationController controller = controller(ja, translation, inpainting);

        Page page = controller.processImage(original, "ja", "es");
        assertSame(original, page.getOriginalImage());
        assertSame(cleaned, page.getCleanedImage());
        assertEquals(PageState.APPROVED, page.getState());
        assertEquals(WorkflowStage.TRANSLATED.name(), page.getMetadata().getState());
        assertTrue(page.getMetadata().getNote().contains("1"));
        assertFalse(page.getMetadata().getProvider().isEmpty());
        assertEquals(BlockState.TRANSLATED, page.getBubbles().get(0).getState());
        assertEquals("Hola", page.getBubbles().get(0).getTranslatedText());
        assertEquals(1, page.getDocument().getTextBlocks().size());
        assertEquals("b1", page.getDocument().getTextBlocks().get(0).getId());
        assertEquals("Hola", page.getDocument().getTextBlocks().get(0).getTranslatedText());
        assertEquals(BlockState.TRANSLATED.name(), page.getDocument().getTextBlocks().get(0).getState());
        // La imagen original no se modifica
        assertEquals(Color.BLUE.getRGB(), original.getRGB(0, 0));
        // Un globo sin texto no se marca como traducido
        Bubble blank = new Bubble("b2", 0, 0, 5, 5, "  ", null, false);
        when(ja.detectBubbles(anyString())).thenReturn(List.of(blank));
        Page blankPage = controller.processImage(original, "ja", "es");
        assertEquals("", blankPage.getBubbles().get(0).getTranslatedText());
        assertEquals(BlockState.DETECTED, blankPage.getBubbles().get(0).getState());
    }

    @Test
    void processImageWrapsTranslationFailure() throws Exception {
        // Un fallo del proveedor de traduccion se convierte en TranslationException
        BufferedImage original = solid(12, 12, Color.BLUE);
        BufferedImage cleaned = solid(12, 12, Color.WHITE);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString()))
                .thenReturn(List.of(new Bubble("b1", 1, 1, 5, 5, "jp", null, false)));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("jp", "ja", "es")).thenThrow(new TranslationException("sin cuota"));
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(eq(original), anyList())).thenReturn(cleaned);
        TranslationController controller = controller(ja, translation, inpainting);

        TranslationException error = assertThrows(TranslationException.class,
                () -> controller.processImage(original, "ja", "es"));
        assertTrue(error.getMessage().contains("sin cuota"));
        assertEquals(Color.BLUE.getRGB(), original.getRGB(0, 0));
    }

    @Test
    void reprocessPreservesProtectedBlocksAndOnlyTranslatesNewOrPending() throws Exception {
        // Pagina con bloques editado, manual y traducido que deben quedar intactos
        BufferedImage original = solid(500, 500, Color.BLUE);
        BufferedImage cleaned = solid(500, 500, Color.WHITE);
        Bubble edited = new Bubble("e1", 10, 10, 40, 30, "viejo", "Mi edicion", true, false);
        edited.setState(BlockState.MANUAL_EDITED);
        edited.getStyle().setFontSize(33);
        edited.getStyle().setColor("#FF0000");
        edited.getStyle().setBold(false);
        edited.getStyle().setRotation(7.0);
        Bubble manual = new Bubble("manual-1", 100, 100, 30, 30, "manual viejo", "Manual", false, true);
        manual.setState(BlockState.MANUAL_EDITED);
        Bubble auto = new Bubble("t1", 200, 200, 30, 30, "auto viejo", "Auto", false, false);
        auto.setState(BlockState.TRANSLATED);
        Bubble pending = new Bubble("p1", 400, 400, 30, 30, "pendiente viejo", "", false, false);
        pending.setState(BlockState.TRANSLATION_PENDING);
        pending.getStyle().setFontSize(22);

        Page page = new Page(2, original, cleaned, List.of(edited, manual, auto, pending));
        page.getDocument().findLayer(Layer.Type.CLEANING).setVisible(false);
        CleaningMask mask = new CleaningMask("mask-1", new Region("r-mask", 5, 5, 20, 20), "manual");
        mask.putParameter("radius", "4");
        page.getDocument().getCleaningMasks().add(mask);
        page.getMetadata().setNote("nota original");
        page.syncDocumentToBubbles("ja", "es");

        // El OCR redetecta e1 con otro texto, p1 pendiente y un bloque nuevo
        Bubble detectedEdited = new Bubble("e1", 10, 10, 40, 30, "nuevo conflicto", null, false);
        Bubble detectedPending = new Bubble("p1", 400, 400, 30, 30, "pendiente nuevo", null, false);
        Bubble detectedNew = new Bubble("", 300, 300, 40, 40, "nuevo texto", null, false);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString()))
                .thenReturn(List.of(detectedEdited, detectedPending, detectedNew));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translateWithContext(eq("nuevo texto"), eq("ja"), eq("es"),
                eq("contexto"), anyMap())).thenReturn("Nuevo traducido");
        when(translation.translateWithContext(eq("pendiente nuevo"), eq("ja"), eq("es"),
                eq("contexto"), anyMap())).thenReturn("Pendiente traducida");
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseWithMasks(eq(original), anyList(), anyList()))
                .thenAnswer(invocation -> copyImage(original));
        TranslationController controller = controller(ja, translation, inpainting);

        Map<String, String> glossary = Map.of("clave", "valor");
        ReprocessResult result = controller.reprocessPageDetailed(page, "ja", "es", glossary, "contexto");
        Page reprocessed = result.getPage();
        assertNotNull(reprocessed);
        assertEquals(3, result.getPreservedBlocks());
        assertEquals(2, result.getNewlyTranslated());
        assertEquals(1, result.getConflicts().size());
        assertTrue(result.getConflicts().get(0).contains("e1"));
        assertTrue(result.getConflicts().get(0).contains("nuevo conflicto"));
        assertTrue(result.getConflicts().get(0).contains("viejo"));
        assertEquals(5, reprocessed.getBubbles().size());

        // Bloque editado conserva texto, estilo, estado y geometria
        Bubble keptEdited = findBubble(reprocessed, "e1");
        assertNotNull(keptEdited);
        assertEquals("viejo", keptEdited.getOriginalText());
        assertEquals("Mi edicion", keptEdited.getTranslatedText());
        assertTrue(keptEdited.isEditedByUser());
        assertEquals(BlockState.MANUAL_EDITED, keptEdited.getState());
        assertEquals(33, keptEdited.getStyle().getFontSize());
        assertEquals("#FF0000", keptEdited.getStyle().getColor());
        assertFalse(keptEdited.getStyle().isBold());
        assertEquals(7.0, keptEdited.getStyle().getRotation(), 1e-9);
        assertEquals(10, keptEdited.getX());
        assertEquals(10, keptEdited.getY());
        assertEquals(40, keptEdited.getWidth());
        assertEquals(30, keptEdited.getHeight());

        // Bloque manual y traducido automatico permanecen sin cambios
        Bubble keptManual = findBubble(reprocessed, "manual-1");
        assertNotNull(keptManual);
        assertEquals("manual viejo", keptManual.getOriginalText());
        assertEquals("Manual", keptManual.getTranslatedText());
        assertTrue(keptManual.isManual());
        assertEquals(BlockState.MANUAL_EDITED, keptManual.getState());
        Bubble keptAuto = findBubble(reprocessed, "t1");
        assertNotNull(keptAuto);
        assertEquals("Auto", keptAuto.getTranslatedText());
        assertEquals(BlockState.TRANSLATED, keptAuto.getState());

        // Bloque pendiente conserva ID/posicion/estilo y recibe la nueva traduccion
        Bubble updatedPending = findBubble(reprocessed, "p1");
        assertNotNull(updatedPending);
        assertEquals("pendiente nuevo", updatedPending.getOriginalText());
        assertEquals("Pendiente traducida", updatedPending.getTranslatedText());
        assertEquals(BlockState.TRANSLATED, updatedPending.getState());
        assertEquals(22, updatedPending.getStyle().getFontSize());
        assertEquals(400, updatedPending.getX());
        assertEquals(400, updatedPending.getY());

        // Bloque nuevo recibe ID estable y traduccion
        Bubble newBlock = null;
        for (Bubble bubble : reprocessed.getBubbles()) {
            if ("Nuevo traducido".equals(bubble.getTranslatedText())) {
                newBlock = bubble;
            }
        }
        assertNotNull(newBlock);
        assertTrue(newBlock.getId().startsWith("auto-"));
        assertEquals("nuevo texto", newBlock.getOriginalText());
        assertEquals(BlockState.TRANSLATED, newBlock.getState());
        assertFalse(newBlock.isManual());

        // Nunca se retradujeron los bloques protegidos
        verify(translation, never()).translateWithContext(eq("viejo"), anyString(), anyString(),
                anyString(), anyMap());
        verify(translation, never()).translateWithContext(eq("manual viejo"), anyString(), anyString(),
                anyString(), anyMap());
        verify(translation, never()).translateWithContext(eq("auto viejo"), anyString(), anyString(),
                anyString(), anyMap());

        // La nueva pagina conserva capas, mascaras, documento y metadatos
        assertSame(original, reprocessed.getOriginalImage());
        assertNotNull(reprocessed.getCleanedImage());
        assertFalse(reprocessed.getDocument().isLayerVisible(Layer.Type.CLEANING));
        assertEquals(1, reprocessed.getDocument().getCleaningMasks().size());
        assertEquals("4", reprocessed.getDocument().getCleaningMasks().get(0).getParameters().get("radius"));
        assertEquals(5, reprocessed.getDocument().getTextBlocks().size());
        assertEquals(WorkflowStage.TRANSLATED.name(), reprocessed.getMetadata().getState());
        assertTrue(reprocessed.getMetadata().getNote().contains("3 conservados"));
        assertTrue(reprocessed.getMetadata().getNote().contains("2 traducidos"));
        assertTrue(reprocessed.getMetadata().getNote().contains("1 conflictos"));

        // La pagina original no se modifica durante el reproceso
        assertEquals(4, page.getBubbles().size());
        assertSame(cleaned, page.getCleanedImage());
        assertEquals("nota original", page.getMetadata().getNote());
        Bubble originalPending = findBubble(page, "p1");
        assertEquals("pendiente viejo", originalPending.getOriginalText());
        assertEquals("", originalPending.getTranslatedText());
        assertEquals(BlockState.TRANSLATION_PENDING, originalPending.getState());
        assertEquals(4, page.getDocument().getTextBlocks().size());
    }

    @Test
    void reprocessWithNoDetectionsKeepsProtectedBlocksWithoutCallingProvider() throws Exception {
        // Sin detecciones OCR no se traduce nada y se conservan los bloques existentes
        BufferedImage original = solid(40, 40, Color.BLUE);
        BufferedImage cleaned = solid(40, 40, Color.WHITE);
        Bubble protectedBubble = new Bubble("e1", 1, 1, 20, 20, "orig", "Trad", true, false);
        protectedBubble.setState(BlockState.MANUAL_EDITED);
        Page page = new Page(0, original, cleaned, List.of(protectedBubble));
        page.syncDocumentToBubbles("ja", "es");
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of());
        TranslationProvider translation = mock(TranslationProvider.class);
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(eq(original), anyList())).thenAnswer(invocation -> copyImage(original));
        TranslationController controller = controller(ja, translation, inpainting);

        ReprocessResult result = controller.reprocessPageDetailed(page, "ja", "es", null, "");
        assertEquals(1, result.getPreservedBlocks());
        assertEquals(0, result.getNewlyTranslated());
        assertTrue(result.getConflicts().isEmpty());
        assertEquals(1, result.getPage().getBubbles().size());
        assertEquals("Trad", result.getPage().getBubbles().get(0).getTranslatedText());
        assertEquals(BlockState.MANUAL_EDITED, result.getPage().getBubbles().get(0).getState());
        assertTrue(result.getPage().getMetadata().getNote().contains("1 conservados, 0 traducidos"));
        verifyNoInteractions(translation);

        // La variante simple reprocessPage devuelve la pagina resultante
        Page simple = controller.reprocessPage(page, "ja", "es");
        assertEquals(1, simple.getBubbles().size());
        assertEquals("Trad", simple.getBubbles().get(0).getTranslatedText());
    }

    @Test
    void reprocessUsesGlossaryExactMatchesWithoutCallingProvider() throws Exception {
        // Una coincidencia exacta de glosario evita la llamada al proveedor
        BufferedImage original = solid(40, 40, Color.BLUE);
        Page page = new Page(0, original);
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString()))
                .thenReturn(List.of(new Bubble("g1", 1, 1, 15, 15, "kage", null, false)));
        TranslationProvider translation = mock(TranslationProvider.class);
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(eq(original), anyList())).thenAnswer(invocation -> copyImage(original));
        TranslationController controller = controller(ja, translation, inpainting);

        ReprocessResult result = controller.reprocessPageDetailed(page, "ja", "es",
                Map.of("kage", "sombra"), "");
        assertEquals(1, result.getNewlyTranslated());
        Bubble translated = findBubble(result.getPage(), "g1");
        assertNotNull(translated);
        assertEquals("sombra", translated.getTranslatedText());
        assertEquals(BlockState.TRANSLATED, translated.getState());
        verifyNoInteractions(translation);
    }

    @Test
    void reprocessFailuresLeaveOriginalPageUnchanged() throws Exception {
        // OCR fallido: excepcion clara y pagina original intacta
        BufferedImage original = solid(40, 40, Color.BLUE);
        BufferedImage cleaned = solid(40, 40, Color.WHITE);
        Bubble existing = new Bubble("e1", 1, 1, 20, 20, "viejo", "Trad", true, false);
        existing.setState(BlockState.MANUAL_EDITED);
        existing.getStyle().setFontSize(20);
        Page page = new Page(0, original, cleaned, List.of(existing));
        page.getMetadata().setNote("nota original");
        page.syncDocumentToBubbles("ja", "es");

        OcrProvider failingOcr = mock(OcrProvider.class);
        when(failingOcr.detectBubbles(anyString())).thenThrow(new OcrException("motor caido"));
        TranslationProvider translation = mock(TranslationProvider.class);
        InpaintingService inpainting = mock(InpaintingService.class);
        TranslationController ocrController = controller(failingOcr, translation, inpainting);
        TranslationException ocrError = assertThrows(TranslationException.class,
                () -> ocrController.reprocessPageDetailed(page, "ja", "es", null, ""));
        assertTrue(ocrError.getMessage().contains("motor caido"));
        assertSame(cleaned, page.getCleanedImage());
        assertEquals(1, page.getBubbles().size());
        assertEquals("nota original", page.getMetadata().getNote());

        // Traduccion fallida a mitad del lote: no se aplica ningun cambio parcial
        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(List.of(
                new Bubble("n1", 120, 120, 10, 10, "uno", null, false),
                new Bubble("n2", 220, 220, 10, 10, "dos", null, false)));
        TranslationProvider failingTranslation = mock(TranslationProvider.class);
        when(failingTranslation.translateWithContext(eq("uno"), anyString(), anyString(),
                anyString(), anyMap())).thenReturn("Uno");
        when(failingTranslation.translateWithContext(eq("dos"), anyString(), anyString(),
                anyString(), anyMap())).thenThrow(new TranslationException("sin cuota"));
        InpaintingService copyInpainting = mock(InpaintingService.class);
        when(copyInpainting.eraseText(eq(original), anyList())).thenAnswer(invocation -> copyImage(original));
        TranslationController translationController = controller(ja, failingTranslation, copyInpainting);
        TranslationException translationError = assertThrows(TranslationException.class,
                () -> translationController.reprocessPageDetailed(page, "ja", "es", null, ""));
        assertTrue(translationError.getMessage().contains("sin cuota"));
        assertEquals(1, page.getBubbles().size());
        assertEquals("viejo", page.getBubbles().get(0).getOriginalText());
        assertEquals("Trad", page.getBubbles().get(0).getTranslatedText());
        assertSame(cleaned, page.getCleanedImage());
        assertEquals("nota original", page.getMetadata().getNote());
        verifyNoInteractions(copyInpainting);

        // Inpainting fallido tras el OCR: la pagina original no se toca
        OcrProvider emptyOcr = mock(OcrProvider.class);
        when(emptyOcr.detectBubbles(anyString())).thenReturn(List.of());
        InpaintingService failingInpainting = mock(InpaintingService.class);
        when(failingInpainting.eraseText(any(), anyList())).thenThrow(new InpaintingException("roto"));
        TranslationController inpaintingController = controller(emptyOcr, translation, failingInpainting);
        TranslationException inpaintingError = assertThrows(TranslationException.class,
                () -> inpaintingController.reprocessPageDetailed(page, "ja", "es", null, ""));
        assertTrue(inpaintingError.getMessage().contains("inpainting"));
        assertSame(cleaned, page.getCleanedImage());
        assertEquals(1, page.getBubbles().size());

        // Pagina nula, imagen nula y proveedor ausente
        assertThrows(TranslationException.class,
                () -> inpaintingController.reprocessPageDetailed(null, "ja", "es", null, ""));
        Page nullImage = new Page(0, null);
        assertThrows(TranslationException.class,
                () -> inpaintingController.reprocessPageDetailed(nullImage, "ja", "es", null, ""));
        OcrProvider newOcr = mock(OcrProvider.class);
        when(newOcr.detectBubbles(anyString()))
                .thenReturn(List.of(new Bubble("n1", 0, 0, 10, 10, "nuevo", null, false)));
        InpaintingService unusedInpainting = mock(InpaintingService.class);
        TranslationController noProvider = controller(newOcr, null, unusedInpainting);
        Page emptyPage = new Page(1, original);
        TranslationException providerError = assertThrows(TranslationException.class,
                () -> noProvider.reprocessPageDetailed(emptyPage, "ja", "es", null, ""));
        assertTrue(providerError.getMessage().contains("proveedor"));
        assertTrue(emptyPage.getBubbles().isEmpty());
    }

    @Test
    void translateBlockIsAtomicAndUsesContextAndGlossary() throws Exception {
        // Traduccion individual exitosa con contexto y glosario
        Map<String, String> glossary = Map.of("kage", "sombra");
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translateWithContext("texto", "ja", "es", "ctx", glossary)).thenReturn("Nueva");
        TranslationController controller = controller(null, translation, null);
        Bubble bubble = new Bubble("b1", 0, 0, 10, 10, "texto", "Vieja", true, false);
        bubble.setState(BlockState.MANUAL_EDITED);
        assertEquals("Nueva", controller.translateBlock(bubble, "JA", "ES", glossary, "ctx"));
        assertEquals("Nueva", bubble.getTranslatedText());
        assertEquals(BlockState.TRANSLATED, bubble.getState());
        assertTrue(bubble.isEditedByUser());

        // Coincidencia exacta de glosario sin llamar al proveedor
        Bubble glossaryBubble = new Bubble("b2", 0, 0, 10, 10, "kage", null, false);
        assertEquals("sombra", controller.translateBlock(glossaryBubble, "ja", "es", glossary, ""));
        assertEquals(BlockState.TRANSLATED, glossaryBubble.getState());
        verify(translation, never()).translateWithContext(eq("kage"), anyString(), anyString(),
                anyString(), anyMap());

        // Texto vacio limpia la traduccion y queda pendiente
        Bubble blank = new Bubble("b3", 0, 0, 10, 10, "   ", "Vieja", false, false);
        assertEquals("", controller.translateBlock(blank, "ja", "es", glossary, ""));
        assertEquals("", blank.getTranslatedText());
        assertEquals(BlockState.TRANSLATION_PENDING, blank.getState());

        // Un fallo del proveedor conserva la traduccion previa intacta
        TranslationProvider failing = mock(TranslationProvider.class);
        when(failing.translateWithContext(eq("falla"), anyString(), anyString(),
                anyString(), anyMap())).thenThrow(new TranslationException("sin cuota"));
        TranslationController failingController = controller(null, failing, null);
        Bubble failingBubble = new Bubble("b4", 0, 0, 10, 10, "falla", "Vieja", true, false);
        failingBubble.setState(BlockState.MANUAL_EDITED);
        assertThrows(TranslationException.class,
                () -> failingController.translateBlock(failingBubble, "ja", "es", null, ""));
        assertEquals("Vieja", failingBubble.getTranslatedText());
        assertEquals(BlockState.MANUAL_EDITED, failingBubble.getState());

        // Bloque nulo o sin proveedor
        assertThrows(TranslationException.class,
                () -> controller.translateBlock(null, "ja", "es", null, ""));
        TranslationController noProvider = controller(null, null, null);
        Bubble orphan = new Bubble("b5", 0, 0, 10, 10, "texto", "Vieja", false, false);
        assertThrows(TranslationException.class,
                () -> noProvider.translateBlock(orphan, "ja", "es", null, ""));
        assertEquals("Vieja", orphan.getTranslatedText());
    }

    @Test
    void applyManualCleaningPaintsBubblesAndMasksAndEraserRestoresOriginal() throws Exception {
        // Servicio local real para comprobar los pixeles resultantes
        InpaintingService local = new InpaintingService(null, false, true);
        TranslationController controller = new TranslationController(null, null, null, null, local);
        BufferedImage original = solid(80, 80, Color.BLUE);
        Page page = new Page(0, original, null,
                List.of(new Bubble("b1", 10, 10, 20, 20, "texto", null, false)));

        controller.applyManualCleaning(page);
        BufferedImage first = page.getCleanedImage();
        assertNotNull(first);
        assertEquals(Color.WHITE.getRGB(), first.getRGB(20, 20));
        assertEquals(Color.BLUE.getRGB(), first.getRGB(70, 70));
        assertTrue(page.getMetadata().getNote().contains("0 mascara"));

        // Mascara rectangular manual: se limpia su zona y queda aplicada
        CleaningMask rect = new CleaningMask("m1", new Region("r1", 50, 50, 15, 15), "manual");
        page.getCleaningMasks().add(rect);
        controller.applyManualCleaning(page);
        BufferedImage second = page.getCleanedImage();
        assertEquals(Color.WHITE.getRGB(), second.getRGB(57, 57));
        assertEquals(Color.WHITE.getRGB(), second.getRGB(20, 20));
        assertEquals("APPLIED", rect.getState());
        assertTrue(page.getMetadata().getNote().contains("1 mascara"));

        // Mascara de borrador: restaura los pixeles originales sobre la limpieza
        CleaningMask eraser = new CleaningMask("e1", new Region("re", 45, 45, 25, 25), "manual");
        eraser.setType("erase");
        page.getCleaningMasks().add(eraser);
        controller.applyManualCleaning(page);
        BufferedImage third = page.getCleanedImage();
        assertEquals(Color.BLUE.getRGB(), third.getRGB(57, 57));
        assertEquals(Color.WHITE.getRGB(), third.getRGB(20, 20));
        assertEquals("APPLIED", eraser.getState());
        assertEquals("APPLIED", rect.getState());
        // El original nunca se modifica y el documento conserva las mascaras
        assertEquals(Color.BLUE.getRGB(), original.getRGB(57, 57));
        assertEquals(Color.BLUE.getRGB(), original.getRGB(20, 20));
        assertEquals(2, page.getCleaningMasks().size());

        // Borrador tipo pincel con un punto y radio restaura un circulo original
        BufferedImage brushOriginal = solid(60, 60, Color.BLUE);
        Page brushPage = new Page(0, brushOriginal, null,
                List.of(new Bubble("b1", 10, 10, 30, 30, "texto", null, false)));
        CleaningMask brushEraser = new CleaningMask("e2", new Region("re2", 0, 0, 1, 1), "manual");
        brushEraser.setType("erase");
        brushEraser.getRegion().setPolygon(List.of(new double[]{25, 25}));
        brushEraser.putParameter("radius", "5");
        brushPage.getCleaningMasks().add(brushEraser);
        controller.applyManualCleaning(brushPage);
        BufferedImage brushCleaned = brushPage.getCleanedImage();
        assertEquals(Color.BLUE.getRGB(), brushCleaned.getRGB(25, 25));
        assertEquals(Color.WHITE.getRGB(), brushCleaned.getRGB(12, 12));
        assertEquals(Color.BLUE.getRGB(), brushOriginal.getRGB(25, 25));
    }

    @Test
    void applyManualCleaningFailureKeepsPreviousCleanedImageAndRestoreWorks() throws Exception {
        BufferedImage original = solid(20, 20, Color.BLUE);
        BufferedImage previous = solid(20, 20, Color.GREEN);
        Page page = new Page(0, original, previous,
                List.of(new Bubble("b1", 2, 2, 5, 5, "texto", null, false)));
        page.getMetadata().setNote("nota previa");
        InpaintingService failing = mock(InpaintingService.class);
        when(failing.eraseText(any(), anyList())).thenThrow(new InpaintingException("roto"));
        TranslationController controller = new TranslationController(null, null, null, null, failing);

        TranslationException error = assertThrows(TranslationException.class,
                () -> controller.applyManualCleaning(page));
        assertTrue(error.getMessage().contains("inpainting"));
        assertSame(previous, page.getCleanedImage());
        assertEquals("nota previa", page.getMetadata().getNote());
        assertEquals(Color.GREEN.getRGB(), previous.getRGB(0, 0));
        assertEquals(Color.BLUE.getRGB(), original.getRGB(0, 0));

        // Sin globos ni mascaras se limpia la vista y queda pendiente de limpieza
        Page empty = new Page(0, original, previous, List.of());
        controller.applyManualCleaning(empty);
        assertNull(empty.getCleanedImage());
        assertEquals(WorkflowStage.CLEANING_PENDING.name(), empty.getMetadata().getState());
        assertThrows(TranslationException.class, () -> controller.applyManualCleaning(null));

        // Restaurar original oculta la limpieza sin borrar el original
        Page restore = new Page(0, original, previous, List.of());
        controller.restoreOriginal(restore);
        assertNull(restore.getCleanedImage());
        assertSame(original, restore.getOriginalImage());
        assertTrue(restore.getMetadata().getNote().toLowerCase().contains("original"));
        controller.restoreOriginal(null);
    }

    @Test
    void processManualRegionPreservesExistingPageAndAddsManualBubble() throws Exception {
        BufferedImage original = solid(100, 100, Color.BLUE);
        BufferedImage cleaned = solid(100, 100, Color.WHITE);
        BufferedImage newCleaned = solid(100, 100, Color.GREEN);
        Bubble existing = new Bubble("b1", 5, 5, 20, 20, "orig", "Trad", true, false);
        existing.setState(BlockState.MANUAL_EDITED);
        existing.getStyle().setFontSize(30);
        Page page = new Page(2, original, cleaned, List.of(existing));
        page.getDocument().findLayer(Layer.Type.CLEANING).setVisible(false);
        CleaningMask mask = new CleaningMask("mask-1", new Region("r-mask", 1, 1, 5, 5), "manual");
        page.getDocument().getCleaningMasks().add(mask);
        page.syncDocumentToBubbles("ja", "es");

        OcrProvider ja = mock(OcrProvider.class);
        when(ja.detectBubbles(anyString())).thenReturn(Arrays.asList(
                new Bubble("part1", 0, 0, 5, 5, "parte1", null, false),
                null,
                new Bubble("blank", 0, 0, 5, 5, "   ", null, false),
                new Bubble("part2", 0, 0, 5, 5, "parte2", null, false)));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("parte1 parte2", "ja", "es")).thenReturn("Partes");
        InpaintingService inpainting = mock(InpaintingService.class);
        when(inpainting.eraseText(eq(cleaned), anyList())).thenReturn(newCleaned);
        TranslationController controller = controller(ja, translation, inpainting);

        Page result = controller.processManualRegion(page, 10, 20, 30, 40, "ja", "es");
        assertEquals(PageState.EDITED, result.getState());
        assertEquals(2, result.getBubbles().size());
        assertSame(existing, result.getBubbles().get(0));
        assertEquals("Trad", result.getBubbles().get(0).getTranslatedText());
        assertEquals(30, result.getBubbles().get(0).getStyle().getFontSize());
        assertEquals(BlockState.MANUAL_EDITED, result.getBubbles().get(0).getState());

        Bubble manual = findManualBubble(result);
        assertNotNull(manual);
        assertTrue(manual.getId().startsWith("manual-"));
        assertEquals(10, manual.getX());
        assertEquals(20, manual.getY());
        assertEquals(30, manual.getWidth());
        assertEquals(40, manual.getHeight());
        assertEquals("parte1 parte2", manual.getOriginalText());
        assertEquals("Partes", manual.getTranslatedText());
        assertEquals(BlockState.TRANSLATED, manual.getState());

        // Se limpio sobre la imagen limpia previa y se conservaron documento y mascaras
        assertSame(newCleaned, result.getCleanedImage());
        verify(inpainting).eraseText(eq(cleaned), anyList());
        assertFalse(result.getDocument().isLayerVisible(Layer.Type.CLEANING));
        assertEquals(1, result.getDocument().getCleaningMasks().size());
        assertEquals(2, result.getDocument().getTextBlocks().size());
        assertTrue(result.getMetadata().getNote().contains("Region manual"));
        assertSame(original, result.getOriginalImage());

        // El recorte enviado al OCR corresponde exactamente a la seleccion
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(ja).detectBubbles(payload.capture());
        byte[] png = Base64.getDecoder().decode(payload.getValue());
        BufferedImage crop = ImageIO.read(new ByteArrayInputStream(png));
        assertNotNull(crop);
        assertEquals(30, crop.getWidth());
        assertEquals(40, crop.getHeight());

        // La pagina original no se modifica
        assertEquals(1, page.getBubbles().size());
        assertSame(cleaned, page.getCleanedImage());
        assertEquals(1, page.getDocument().getCleaningMasks().size());
    }

    @Test
    void processManualRegionHandlesEmptyTextClampingAndErrors() throws Exception {
        BufferedImage original = solid(100, 100, Color.BLUE);
        // OCR sin texto: se crea bloque manual vacio sin inpainting ni traduccion
        OcrProvider emptyOcr = mock(OcrProvider.class);
        when(emptyOcr.detectBubbles(anyString())).thenReturn(new ArrayList<>(List.of(
                new Bubble("blank", 0, 0, 5, 5, "  ", null, false))));
        TranslationProvider unusedTranslation = mock(TranslationProvider.class);
        InpaintingService unusedInpainting = mock(InpaintingService.class);
        TranslationController emptyController = controller(emptyOcr, unusedTranslation, unusedInpainting);
        Page page = new Page(0, original);
        Page result = emptyController.processManualRegion(page, -10, -10, 30, 30, "ja", "es");
        Bubble manual = findManualBubble(result);
        assertNotNull(manual);
        assertEquals(0, manual.getX());
        assertEquals(0, manual.getY());
        assertEquals(20, manual.getWidth());
        assertEquals(20, manual.getHeight());
        assertEquals("", manual.getOriginalText());
        assertEquals("", manual.getTranslatedText());
        assertEquals(BlockState.MANUAL_EDITED, manual.getState());
        assertSame(original, result.getCleanedImage());
        verifyNoInteractions(unusedTranslation, unusedInpainting);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(emptyOcr).detectBubbles(payload.capture());
        BufferedImage crop = ImageIO.read(new ByteArrayInputStream(
                Base64.getDecoder().decode(payload.getValue())));
        assertEquals(20, crop.getWidth());
        assertEquals(20, crop.getHeight());

        // Seleccion demasiado pequena, pagina nula o sin imagen
        assertThrows(TranslationException.class,
                () -> emptyController.processManualRegion(page, 0, 0, 3, 3, "ja", "es"));
        assertThrows(TranslationException.class,
                () -> emptyController.processManualRegion(null, 0, 0, 30, 30, "ja", "es"));
        assertThrows(TranslationException.class,
                () -> emptyController.processManualRegion(new Page(0, null), 0, 0, 30, 30, "ja", "es"));

        // Fallo de OCR
        OcrProvider failingOcr = mock(OcrProvider.class);
        when(failingOcr.detectBubbles(anyString())).thenThrow(new OcrException("motor"));
        TranslationController ocrController = controller(failingOcr, unusedTranslation, unusedInpainting);
        TranslationException ocrError = assertThrows(TranslationException.class,
                () -> ocrController.processManualRegion(page, 0, 0, 30, 30, "ja", "es"));
        assertTrue(ocrError.getMessage().contains("motor"));
        assertTrue(page.getBubbles().isEmpty());

        // Fallo de inpainting
        OcrProvider textOcr = mock(OcrProvider.class);
        when(textOcr.detectBubbles(anyString()))
                .thenReturn(List.of(new Bubble("p", 0, 0, 5, 5, "texto", null, false)));
        TranslationProvider translation = mock(TranslationProvider.class);
        when(translation.translate("texto", "ja", "es")).thenReturn("Texto");
        InpaintingService failingInpainting = mock(InpaintingService.class);
        when(failingInpainting.eraseText(any(), anyList())).thenThrow(new InpaintingException("roto"));
        TranslationController inpaintingController = controller(textOcr, translation, failingInpainting);
        TranslationException inpaintingError = assertThrows(TranslationException.class,
                () -> inpaintingController.processManualRegion(page, 0, 0, 30, 30, "ja", "es"));
        assertTrue(inpaintingError.getMessage().contains("inpainting"));
        assertTrue(page.getBubbles().isEmpty());

        // Fallo de traduccion y proveedor ausente
        InpaintingService copyInpainting = mock(InpaintingService.class);
        when(copyInpainting.eraseText(any(), anyList())).thenAnswer(invocation -> copyImage(original));
        TranslationProvider failingTranslation = mock(TranslationProvider.class);
        when(failingTranslation.translate("texto", "ja", "es")).thenThrow(new TranslationException("sin cuota"));
        TranslationController translationController = controller(textOcr, failingTranslation, copyInpainting);
        TranslationException translationError = assertThrows(TranslationException.class,
                () -> translationController.processManualRegion(page, 0, 0, 30, 30, "ja", "es"));
        assertTrue(translationError.getMessage().contains("sin cuota"));
        assertTrue(page.getBubbles().isEmpty());

        TranslationController noProvider = controller(textOcr, null, copyInpainting);
        TranslationException providerError = assertThrows(TranslationException.class,
                () -> noProvider.processManualRegion(page, 0, 0, 30, 30, "ja", "es"));
        assertTrue(providerError.getMessage().contains("proveedor"));
        assertTrue(page.getBubbles().isEmpty());
    }
}
