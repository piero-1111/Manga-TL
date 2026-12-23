package com.mangatl.models;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas del modelo editable v2: estilos, regiones, mascaras, adaptador
 * Bubble <-> TextBlock y conservacion de elementos manuales al sincronizar.
 */
class EditableModelTest {

    @Test
    void textStyleValidatesAndCopiesIndependently() {
        TextStyle style = new TextStyle();
        assertEquals("Dialog", style.getFontFamily());
        assertEquals(0, style.getFontSize());
        assertEquals("#000000", style.getColor());
        assertTrue(style.isBold());
        assertFalse(style.isItalic());
        assertEquals("center", style.getHorizontalAlignment());
        assertEquals("middle", style.getVerticalAlignment());
        assertEquals(1.0, style.getLineSpacing(), 1e-9);
        assertEquals(0.0, style.getRotation(), 1e-9);

        style.setFontSize(-5);
        assertEquals(0, style.getFontSize());
        style.setFontSize(999);
        assertEquals(200, style.getFontSize());
        style.setColor("rojo");
        assertEquals("#000000", style.getColor());
        style.setColor("#12AB34");
        assertEquals("#12AB34", style.getColor());
        style.setLineSpacing(0.01);
        assertEquals(0.5, style.getLineSpacing(), 1e-9);
        style.setLineSpacing(99);
        assertEquals(5.0, style.getLineSpacing(), 1e-9);
        style.setLetterSpacing(-99);
        assertEquals(-5.0, style.getLetterSpacing(), 1e-9);
        style.setLetterSpacing(99);
        assertEquals(20.0, style.getLetterSpacing(), 1e-9);
        style.setPadding(-1);
        assertEquals(0, style.getPadding());
        style.setPadding(500);
        assertEquals(100, style.getPadding());
        style.setRotation(-999);
        assertEquals(-360.0, style.getRotation(), 1e-9);
        style.setRotation(999);
        assertEquals(360.0, style.getRotation(), 1e-9);
        style.setHorizontalAlignment("invalida");
        assertEquals("center", style.getHorizontalAlignment());
        style.setVerticalAlignment("top");
        assertEquals("top", style.getVerticalAlignment());

        style.setFontFamily("Serif");
        style.setBold(false);
        style.setItalic(true);
        style.setRotation(12.5);
        TextStyle copy = style.copy();
        copy.setFontFamily("Monospaced");
        copy.setRotation(90);
        assertEquals("Serif", style.getFontFamily());
        assertEquals(12.5, style.getRotation(), 1e-9);
        assertEquals("Monospaced", copy.getFontFamily());
        assertFalse(copy.isBold());
        assertTrue(copy.isItalic());
    }

    @Test
    void bubbleCopyIncludesStyleVisibilityAndState() {
        Bubble bubble = new Bubble("id-1", 1, 2, 30, 40, "orig", "trad", true, true);
        bubble.setVisible(false);
        bubble.setState(BlockState.MANUAL_EDITED);
        bubble.getStyle().setFontSize(33);
        bubble.getStyle().setColor("#00AAFF");
        Bubble copy = bubble.copy();
        assertNotSame(bubble, copy);
        assertNotSame(bubble.getStyle(), copy.getStyle());
        assertEquals("id-1", copy.getId());
        assertEquals(1, copy.getX());
        assertEquals(2, copy.getY());
        assertEquals(30, copy.getWidth());
        assertEquals(40, copy.getHeight());
        assertEquals("orig", copy.getOriginalText());
        assertEquals("trad", copy.getTranslatedText());
        assertTrue(copy.isEditedByUser());
        assertTrue(copy.isManual());
        assertFalse(copy.isVisible());
        assertEquals(BlockState.MANUAL_EDITED, copy.getState());
        assertEquals(33, copy.getStyle().getFontSize());
        assertEquals("#00AAFF", copy.getStyle().getColor());
        // Mutar la copia no altera el original
        copy.getStyle().setFontSize(10);
        copy.setState(BlockState.DETECTED);
        assertEquals(33, bubble.getStyle().getFontSize());
        assertEquals(BlockState.MANUAL_EDITED, bubble.getState());
    }

    @Test
    void regionClampsValidatesAndCopiesPolygon() {
        Region region = new Region("r1", -20, -10, 500, 400);
        assertTrue(region.isValid());
        Region clamped = region.clampedTo(200, 100);
        assertEquals(0.0, clamped.getX(), 1e-9);
        assertEquals(0.0, clamped.getY(), 1e-9);
        assertEquals(200.0, clamped.getWidth(), 1e-9);
        assertEquals(100.0, clamped.getHeight(), 1e-9);
        assertTrue(clamped.isValid());
        // Region completamente fuera aun conserva un tamano minimo valido dentro de la imagen
        Region far = new Region("r2", 500, 500, 10, 10).clampedTo(100, 100);
        assertEquals(99.0, far.getX(), 1e-9);
        assertEquals(99.0, far.getY(), 1e-9);
        assertEquals(1.0, far.getWidth(), 1e-9);
        assertEquals(1.0, far.getHeight(), 1e-9);
        assertEquals("r2", far.getId());

        // El constructor normaliza dimensiones no positivas al minimo de 1 px
        Region normalized = new Region("bad", 0, 0, 0, 5);
        assertTrue(normalized.isValid());
        assertEquals(1.0, normalized.getWidth(), 1e-9);
        assertFalse(new Region("bad", Double.NaN, 0, 5, 5).isValid());
        Region nonFinite = new Region("bad", 0, 0, 5, 5);
        nonFinite.setWidth(Double.NaN);
        assertFalse(nonFinite.isValid());

        List<double[]> points = new ArrayList<>();
        points.add(new double[]{1, 2});
        far.setPolygon(points);
        points.add(new double[]{3, 4});
        assertEquals(1, far.getPolygon().size());
        Region copy = far.copy();
        assertNotSame(far, copy);
        assertEquals(1, copy.getPolygon().size());
    }

    @Test
    void cleaningMaskDefaultsAndCopyAreIndependent() {
        CleaningMask defaults = new CleaningMask();
        assertEquals("rect", defaults.getType());
        assertEquals("PENDING", defaults.getState());
        assertEquals("AUTO", defaults.getOrigin());
        assertNotNull(defaults.getRegion());
        assertTrue(defaults.getParameters().isEmpty());

        Region region = new Region("r", 1, 2, 30, 40);
        CleaningMask mask = new CleaningMask("m1", region, " manual ");
        assertEquals("MANUAL", mask.getOrigin());
        mask.setType("brush");
        mask.setState("APPLIED");
        mask.setRelatedBlockId("b1");
        mask.putParameter("radius", "7");
        mask.putParameter(null, "ignorado");
        assertEquals("7", mask.getParameters().get("radius"));
        // Los parametros expuestos son inmutables
        boolean immutable = false;
        try {
            mask.getParameters().put("x", "y");
        } catch (UnsupportedOperationException e) {
            immutable = true;
        }
        assertTrue(immutable);

        CleaningMask copy = mask.copy();
        assertNotSame(mask, copy);
        assertNotSame(mask.getRegion(), copy.getRegion());
        copy.putParameter("radius", "99");
        copy.setType("polygon");
        copy.setRegion(null);
        assertEquals("7", mask.getParameters().get("radius"));
        assertEquals("brush", mask.getType());
        assertNotNull(mask.getRegion());
        assertEquals("m1", copy.getId());
        assertEquals("MANUAL", copy.getOrigin());
        assertEquals("b1", copy.getRelatedBlockId());
    }

    @Test
    void adapterRoundTripsBubbleAndMapsLegacyStates() {
        Bubble bubble = new Bubble("b1", 12, 34, 56, 78, "origen", "traducido", true, true);
        bubble.setVisible(false);
        bubble.setState(BlockState.MANUAL_EDITED);
        bubble.getStyle().setFontSize(22);
        bubble.getStyle().setBold(false);
        bubble.getStyle().setColor("#223344");

        TextBlock block = BubbleDocumentAdapter.toTextBlock(bubble, "ja", "es");
        assertEquals("b1", block.getId());
        assertEquals("origen", block.getOriginalText());
        assertEquals("traducido", block.getTranslatedText());
        assertEquals("ja", block.getSourceLanguage());
        assertEquals("es", block.getTargetLanguage());
        assertEquals(12.0, block.getRegion().getX(), 1e-9);
        assertEquals(34.0, block.getRegion().getY(), 1e-9);
        assertEquals(56.0, block.getRegion().getWidth(), 1e-9);
        assertEquals(78.0, block.getRegion().getHeight(), 1e-9);
        assertTrue(block.isManual());
        assertTrue(block.isEditedByUser());
        assertFalse(block.isVisible());
        assertEquals("MANUAL_EDITED", block.getState());
        assertEquals("b1-region", block.getRegion().getId());
        assertEquals(22, block.getStyle().getFontSize());
        assertEquals("#223344", block.getStyle().getColor());

        Bubble restored = BubbleDocumentAdapter.toBubble(block);
        assertEquals("b1", restored.getId());
        assertEquals(12, restored.getX());
        assertEquals(34, restored.getY());
        assertEquals(56, restored.getWidth());
        assertEquals(78, restored.getHeight());
        assertEquals("origen", restored.getOriginalText());
        assertEquals("traducido", restored.getTranslatedText());
        assertTrue(restored.isManual());
        assertTrue(restored.isEditedByUser());
        assertFalse(restored.isVisible());
        assertEquals(BlockState.MANUAL_EDITED, restored.getState());
        assertEquals(22, restored.getStyle().getFontSize());
        assertFalse(restored.getStyle().isBold());

        // Estados antiguos se degradan a valores seguros
        TextBlock legacyEdited = new TextBlock();
        legacyEdited.setState("EDITED");
        assertEquals(BlockState.MANUAL_EDITED, BubbleDocumentAdapter.toBubble(legacyEdited).getState());
        TextBlock legacyPending = new TextBlock();
        legacyPending.setState("PENDING");
        assertEquals(BlockState.TRANSLATION_PENDING, BubbleDocumentAdapter.toBubble(legacyPending).getState());
        TextBlock unknownWithText = new TextBlock();
        unknownWithText.setState("RARO");
        unknownWithText.setTranslatedText("algo");
        assertEquals(BlockState.TRANSLATED, BubbleDocumentAdapter.toBubble(unknownWithText).getState());

        // Entradas nulas no rompen el adaptador
        assertNotNull(BubbleDocumentAdapter.toTextBlock(null, "ja", "es"));
        assertNotNull(BubbleDocumentAdapter.toBubble(null));
        Bubble noId = new Bubble();
        noId.setId("  ");
        TextBlock generated = BubbleDocumentAdapter.toTextBlock(noId, "ja", "es");
        assertTrue(generated.getId().startsWith("block-"));
        Bubble empty = BubbleDocumentAdapter.toBubble(new TextBlock());
        assertEquals(1, empty.getWidth());
        assertEquals(1, empty.getHeight());
    }

    @Test
    void syncDocumentPreservesLayersMasksAndManualRegions() {
        Page page = new Page(0, new BufferedImage(50, 50, BufferedImage.TYPE_INT_RGB));
        PageDocument document = page.getDocument();
        document.findLayer(Layer.Type.MANUAL).setVisible(false);
        CleaningMask mask = new CleaningMask("mask-1", new Region("region-mask", 1, 2, 3, 4), "manual");
        mask.putParameter("radius", "5");
        document.getCleaningMasks().add(mask);
        Region manualRegion = new Region("region-manual", 5, 5, 20, 20);
        manualRegion.setPolygon(List.of(new double[]{5, 5}, new double[]{25, 5}, new double[]{25, 25}));
        document.getRegions().add(manualRegion);
        Region oldAuto = new Region("old-bubble-region", 0, 0, 10, 10);
        document.getRegions().add(oldAuto);

        Bubble bubble = new Bubble("b1", 10, 10, 30, 20, "origen", "texto", false);
        page.getBubbles().add(bubble);
        page.syncDocumentToBubbles("ko", "en");

        assertEquals("page-1", document.getPageId());
        assertEquals(1, document.getTextBlocks().size());
        assertEquals("ko", document.getTextBlocks().get(0).getSourceLanguage());
        assertEquals("en", document.getTextBlocks().get(0).getTargetLanguage());
        assertFalse(document.isLayerVisible(Layer.Type.MANUAL));
        assertEquals(1, document.getCleaningMasks().size());
        assertEquals("mask-1", document.getCleaningMasks().get(0).getId());
        assertEquals("5", document.getCleaningMasks().get(0).getParameters().get("radius"));
        // La region manual se conserva; la antigua asociada a globo se reemplaza
        boolean hasManual = false;
        boolean hasOldAuto = false;
        boolean hasBubbleRegion = false;
        for (Region region : document.getRegions()) {
            if ("region-manual".equals(region.getId())) {
                hasManual = true;
                assertEquals(3, region.getPolygon().size());
            }
            if ("old-bubble-region".equals(region.getId())) {
                hasOldAuto = true;
            }
            if ("b1-region".equals(region.getId())) {
                hasBubbleRegion = true;
            }
        }
        assertTrue(hasManual);
        assertFalse(hasOldAuto);
        assertTrue(hasBubbleRegion);
        // Sincronizar de nuevo con cero globos limpia bloques pero conserva regiones manuales
        page.setBubbles(List.of());
        page.syncDocumentToBubbles("ko", "en");
        assertTrue(document.getTextBlocks().isEmpty());
        assertEquals(1, document.getRegions().size());
        assertEquals("region-manual", document.getRegions().get(0).getId());
        assertNotNull(document.getProcessingMetadata());
    }

    @Test
    void applyDocumentToPageRestoresBubblesLayersMasksAndMetadata() {
        Page source = new Page(0, new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB));
        Bubble bubble = new Bubble("b1", 1, 2, 10, 12, "orig", "trad", true);
        bubble.setState(BlockState.TRANSLATED);
        source.getBubbles().add(bubble);
        source.getDocument().findLayer(Layer.Type.CLEANING).setVisible(false);
        CleaningMask mask = new CleaningMask("m1", new Region("r", 0, 0, 5, 5), "manual");
        source.getDocument().getCleaningMasks().add(mask);
        source.getMetadata().setState(WorkflowStage.REVIEW_PENDING.name());
        source.getMetadata().setNote("nota");
        source.syncDocumentToBubbles("ja", "es");
        PageDocument document = source.getDocument().copy();

        Page target = new Page(0, new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB));
        BubbleDocumentAdapter.applyDocumentToPage(target, document);
        assertEquals(1, target.getBubbles().size());
        assertEquals("b1", target.getBubbles().get(0).getId());
        assertEquals("trad", target.getBubbles().get(0).getTranslatedText());
        assertFalse(target.getDocument().isLayerVisible(Layer.Type.CLEANING));
        assertEquals(1, target.getCleaningMasks().size());
        assertEquals("m1", target.getCleaningMasks().get(0).getId());
        assertEquals(WorkflowStage.REVIEW_PENDING.name(), target.getMetadata().getState());
        assertEquals("nota", target.getMetadata().getNote());
        // Copia profunda: mutar el documento original no cambia la pagina destino
        document.getCleaningMasks().get(0).setState("IGNORED");
        assertEquals("PENDING", target.getCleaningMasks().get(0).getState());
        // Nulos no lanzan
        BubbleDocumentAdapter.applyDocumentToPage(null, document);
        BubbleDocumentAdapter.applyDocumentToPage(target, null);
    }

    @Test
    void projectGlossaryTrimsAndIgnoresInvalidKeys() {
        Project project = new Project();
        assertNotNull(project.getGlossary());
        project.putGlossaryEntry("  kage ", " sombra ");
        project.putGlossaryEntry("", "x");
        project.putGlossaryEntry(null, "x");
        assertEquals("sombra", project.getGlossary().get("kage"));
        assertEquals(1, project.getGlossary().size());
        project.setGlossary(java.util.Map.of(" a ", " b ", "  ", "ignorado"));
        assertEquals(1, project.getGlossary().size());
        assertEquals("b", project.getGlossary().get("a"));
        project.setGlossary(null);
        assertTrue(project.getGlossary().isEmpty());
    }
}
