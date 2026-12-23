package com.mangatl.models;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias de los modelos Bubble, Page, ProcessingSession y PageState.
 */
class ModelsTest {

    @Test
    void bubbleStoresAndReturnsAllFields() {
        // Creamos un globo con todos sus datos
        Bubble bubble = new Bubble("1", 10, 20, 100, 50, "日本語", "Espanol", true);
        // Verificamos cada getter
        assertEquals("1", bubble.getId());
        assertEquals(10, bubble.getX());
        assertEquals(20, bubble.getY());
        assertEquals(100, bubble.getWidth());
        assertEquals(50, bubble.getHeight());
        assertEquals("日本語", bubble.getOriginalText());
        assertEquals("Espanol", bubble.getTranslatedText());
        assertTrue(bubble.isEditedByUser());
        // Verificamos que toString incluya datos clave
        assertTrue(bubble.toString().contains("originalText='日本語'"));
    }

    @Test
    void bubbleDefaultConstructorAndSetters() {
        // El constructor vacio inicializa valores neutros
        Bubble bubble = new Bubble();
        assertNull(bubble.getId());
        assertEquals(0, bubble.getX());
        assertFalse(bubble.isEditedByUser());
        // Los setters actualizan cada campo
        bubble.setId("9");
        bubble.setX(1);
        bubble.setY(2);
        bubble.setWidth(3);
        bubble.setHeight(4);
        bubble.setOriginalText("원본");
        bubble.setTranslatedText("traducido");
        bubble.setEditedByUser(true);
        assertEquals("9", bubble.getId());
        assertEquals(1, bubble.getX());
        assertEquals(2, bubble.getY());
        assertEquals(3, bubble.getWidth());
        assertEquals(4, bubble.getHeight());
        assertEquals("원본", bubble.getOriginalText());
        assertEquals("traducido", bubble.getTranslatedText());
        assertTrue(bubble.isEditedByUser());
    }

    @Test
    void pageTracksOriginalCleanedAndBubbles() {
        // Creamos una pagina con imagen de 4x4
        BufferedImage original = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        BufferedImage cleaned = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        Page page = new Page(2, original);
        // Estado inicial pendiente y sin imagen limpia
        assertEquals(2, page.getIndex());
        assertEquals(PageState.PENDING, page.getState());
        assertNull(page.getCleanedImage());
        assertSame(original, page.getDisplayImage());
        assertTrue(page.getBubbles().isEmpty());
        // Al asignar imagen limpia y globos se reflejan correctamente
        page.setCleanedImage(cleaned);
        page.setBubbles(List.of(new Bubble("1", 0, 0, 2, 2, "a", "b", false)));
        assertSame(cleaned, page.getDisplayImage());
        assertEquals(1, page.getBubbles().size());
        page.setState(PageState.EDITED);
        assertEquals(PageState.EDITED, page.getState());
        // Reemplazar globos conserva la lista interna
        page.setBubbles(List.of());
        assertTrue(page.getBubbles().isEmpty());
    }

    @Test
    void processingSessionDefaultsAndSetters() {
        // La sesion vacia usa idiomas por defecto
        ProcessingSession session = new ProcessingSession();
        assertEquals("ja", session.getSourceLanguage());
        assertEquals("es", session.getTargetLanguage());
        assertEquals(PageState.PENDING, session.getState());
        // Se pueden agregar paginas y cambiar idiomas
        session.addPage(new Page(0, new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB)));
        session.addPage(null);
        assertEquals(1, session.getPages().size());
        session.setSourceLanguage("ko");
        session.setTargetLanguage("en");
        assertEquals("ko", session.getSourceLanguage());
        assertEquals("en", session.getTargetLanguage());
        session.setState(PageState.PROCESSING);
        assertEquals(PageState.PROCESSING, session.getState());
        // Los setters de proveedores aceptan nulos sin fallar
        session.setOcrProvider(null);
        session.setTranslationProvider(null);
        assertNull(session.getOcrProvider());
        assertNull(session.getTranslationProvider());
    }

    @Test
    void pageStateEnumContainsExpectedValues() {
        // Verificamos que existan todos los estados documentados
        assertEquals(5, PageState.values().length);
        assertEquals(PageState.APPROVED, PageState.valueOf("APPROVED"));
    }
}
