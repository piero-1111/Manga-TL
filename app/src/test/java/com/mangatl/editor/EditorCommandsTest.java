package com.mangatl.editor;

import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Layer;
import com.mangatl.models.Page;
import com.mangatl.models.Region;
import com.mangatl.models.TextStyle;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de los comandos reversibles del editor y del historial acotado.
 */
class EditorCommandsTest {

    private Page newPage() {
        return new Page(0, new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB));
    }

    private Bubble newBubble(String id) {
        return new Bubble(id, 10, 20, 60, 30, "origen", "texto", false);
    }

    @Test
    void historyExecutesUndoesRedoesAndClearsRedoOnNewCommand() {
        Bubble bubble = newBubble("1");
        CommandHistory history = new CommandHistory();
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
        assertFalse(history.undo());
        assertFalse(history.redo());
        assertNull(history.peekUndoDescription());

        history.execute(new MoveElementCommand(bubble, 10, 20, 50, 60));
        assertEquals(50, bubble.getX());
        assertEquals(60, bubble.getY());
        assertEquals("Move element", history.peekUndoDescription());
        assertTrue(history.canUndo());
        assertFalse(history.canRedo());
        assertEquals(1, history.getUndoSize());

        // Deshacer restaura posicion exacta y habilita redo
        assertTrue(history.undo());
        assertEquals(10, bubble.getX());
        assertEquals(20, bubble.getY());
        assertEquals("Move element", history.peekRedoDescription());
        assertTrue(history.canRedo());

        // Rehacer reaplica
        assertTrue(history.redo());
        assertEquals(50, bubble.getX());
        assertEquals(60, bubble.getY());

        // Volver a deshacer y ejecutar uno nuevo limpia la pila de redo
        history.undo();
        history.execute(new MoveElementCommand(bubble, 10, 20, 30, 40));
        assertEquals(30, bubble.getX());
        assertFalse(history.canRedo());
        assertNull(history.peekRedoDescription());

        history.clear();
        assertFalse(history.canUndo());
        assertEquals(0, history.getUndoSize());
    }

    @Test
    void historyIsBoundedToMaxSize() {
        Bubble bubble = newBubble("1");
        CommandHistory history = new CommandHistory(3);
        assertEquals(3, history.getMaxSize());
        for (int i = 0; i < 10; i++) {
            history.execute(new MoveElementCommand(bubble, i * 10, 0, (i + 1) * 10, 0));
        }
        assertEquals(3, history.getUndoSize());
        // Solo las tres ultimas posiciones se pueden deshacer
        assertTrue(history.undo());
        assertEquals(90, bubble.getX());
        assertTrue(history.undo());
        assertEquals(80, bubble.getX());
        assertTrue(history.undo());
        assertEquals(70, bubble.getX());
        assertFalse(history.canUndo());
        // Un limite invalido se normaliza a 1
        CommandHistory tiny = new CommandHistory(0);
        assertEquals(1, tiny.getMaxSize());
    }

    @Test
    void moveAndResizeCommandsAreReversible() {
        Bubble bubble = newBubble("1");
        MoveElementCommand move = new MoveElementCommand(bubble, 10, 20, 40, 50);
        assertEquals("Move element", move.description());
        move.execute();
        assertEquals(40, bubble.getX());
        assertEquals(50, bubble.getY());
        move.undo();
        assertEquals(10, bubble.getX());
        assertEquals(20, bubble.getY());

        ResizeElementCommand resize = new ResizeElementCommand(bubble, 10, 20, 60, 30, 5, 8, 120, 90);
        assertEquals("Resize element", resize.description());
        resize.execute();
        assertEquals(5, bubble.getX());
        assertEquals(8, bubble.getY());
        assertEquals(120, bubble.getWidth());
        assertEquals(90, bubble.getHeight());
        resize.undo();
        assertEquals(10, bubble.getX());
        assertEquals(20, bubble.getY());
        assertEquals(60, bubble.getWidth());
        assertEquals(30, bubble.getHeight());

        // El comando nunca deja dimensiones menores que 1
        ResizeElementCommand degenerate = new ResizeElementCommand(bubble, 10, 20, 60, 30, 0, 0, 0, -5);
        degenerate.execute();
        assertEquals(1, bubble.getWidth());
        assertEquals(1, bubble.getHeight());
        // Comandos con nulo no lanzan excepciones
        new MoveElementCommand(null, 0, 0, 1, 1).execute();
        new ResizeElementCommand(null, 0, 0, 1, 1, 1, 1, 2, 2).execute();
    }

    @Test
    void editTextAndStyleCommandsRestorePreviousState() {
        Bubble bubble = newBubble("1");
        bubble.setState(BlockState.TRANSLATED);
        EditTextCommand edit = new EditTextCommand(bubble, "texto", "nuevo", false, true);
        assertEquals("Edit text", edit.description());
        edit.execute();
        assertEquals("nuevo", bubble.getTranslatedText());
        assertTrue(bubble.isEditedByUser());
        edit.undo();
        assertEquals("texto", bubble.getTranslatedText());
        assertFalse(bubble.isEditedByUser());

        TextStyle oldStyle = new TextStyle();
        oldStyle.setFontSize(12);
        bubble.setStyle(oldStyle);
        TextStyle newStyle = oldStyle.copy();
        newStyle.setFontSize(28);
        newStyle.setBold(false);
        newStyle.setColor("#FF0000");
        newStyle.setRotation(15);
        ChangeTextStyleCommand style = new ChangeTextStyleCommand(bubble, oldStyle, newStyle);
        assertEquals("Change text style", style.description());
        style.execute();
        assertEquals(28, bubble.getStyle().getFontSize());
        assertEquals("#FF0000", bubble.getStyle().getColor());
        assertEquals(15.0, bubble.getStyle().getRotation(), 1e-9);
        // Mutar el estilo original no afecta al comando ni al globo
        oldStyle.setFontSize(99);
        style.undo();
        assertEquals(12, bubble.getStyle().getFontSize());
    }

    @Test
    void addAndDeleteTextBlockCommandsPreserveOrderAndIdentity() {
        Page page = newPage();
        Bubble first = newBubble("1");
        Bubble second = newBubble("2");
        page.getBubbles().add(first);

        AddTextBlockCommand add = new AddTextBlockCommand(page, second);
        assertEquals("Add text block", add.description());
        add.execute();
        assertEquals(2, page.getBubbles().size());
        assertTrue(page.getBubbles().contains(second));
        // Ejecutarlo dos veces no duplica la misma instancia
        add.execute();
        assertEquals(2, page.getBubbles().size());
        add.undo();
        assertFalse(page.getBubbles().contains(second));
        assertTrue(page.getBubbles().contains(first));

        DeleteTextBlockCommand delete = new DeleteTextBlockCommand(page, first);
        assertEquals("Delete text block", delete.description());
        delete.execute();
        assertTrue(page.getBubbles().isEmpty());
        delete.undo();
        assertEquals(1, page.getBubbles().size());
        assertEquals("1", page.getBubbles().get(0).getId());

        // Insertar en medio y restaurar conserva el indice original
        page.getBubbles().add(second);
        Bubble middle = newBubble("middle");
        page.getBubbles().add(1, middle);
        DeleteTextBlockCommand deleteMiddle = new DeleteTextBlockCommand(page, middle);
        deleteMiddle.execute();
        assertEquals(2, page.getBubbles().size());
        deleteMiddle.undo();
        assertEquals(3, page.getBubbles().size());
        assertEquals("middle", page.getBubbles().get(1).getId());
    }

    @Test
    void maskCommandAddsModifiesAndRemovesWithoutSharingInstances() {
        Page page = newPage();
        Region geometry = new Region("region-a", 5, 6, 40, 30);
        CleaningMask created = new CleaningMask("mask-1", geometry, "manual");
        created.setType("brush");
        created.putParameter("radius", "8");

        ModifyCleaningMaskCommand add = new ModifyCleaningMaskCommand(page.getDocument(), null, created);
        assertEquals("Modify cleaning mask", add.description());
        add.execute();
        assertEquals(1, page.getCleaningMasks().size());
        // El comando guarda una copia: mutar el original no altera el documento
        created.putParameter("radius", "99");
        assertEquals("8", page.getCleaningMasks().get(0).getParameters().get("radius"));

        CleaningMask replacement = page.getCleaningMasks().get(0).copy();
        replacement.setType("polygon");
        replacement.putParameter("radius", "2");
        ModifyCleaningMaskCommand modify = new ModifyCleaningMaskCommand(
                page.getDocument(), page.getCleaningMasks().get(0), replacement);
        modify.execute();
        assertEquals(1, page.getCleaningMasks().size());
        assertEquals("polygon", page.getCleaningMasks().get(0).getType());
        assertEquals("2", page.getCleaningMasks().get(0).getParameters().get("radius"));
        modify.undo();
        assertEquals(1, page.getCleaningMasks().size());
        assertEquals("brush", page.getCleaningMasks().get(0).getType());
        assertEquals("8", page.getCleaningMasks().get(0).getParameters().get("radius"));

        ModifyCleaningMaskCommand remove = new ModifyCleaningMaskCommand(
                page.getDocument(), page.getCleaningMasks().get(0), null);
        remove.execute();
        assertTrue(page.getCleaningMasks().isEmpty());
        remove.undo();
        assertEquals(1, page.getCleaningMasks().size());
        assertEquals("mask-1", page.getCleaningMasks().get(0).getId());
    }

    @Test
    void layerVisibilityCommandRestoresPreviousVisibility() {
        Page page = newPage();
        Layer textLayer = page.getDocument().findLayer(Layer.Type.TEXT);
        assertTrue(textLayer.isVisible());
        ToggleLayerVisibilityCommand hide = new ToggleLayerVisibilityCommand(
                page.getDocument(), Layer.Type.TEXT, false);
        assertEquals("Toggle layer visibility", hide.description());
        hide.execute();
        assertFalse(page.getDocument().isLayerVisible(Layer.Type.TEXT));
        hide.undo();
        assertTrue(page.getDocument().isLayerVisible(Layer.Type.TEXT));
        // Si el estado previo era oculto, undo lo devuelve a oculto
        hide.execute();
        ToggleLayerVisibilityCommand show = new ToggleLayerVisibilityCommand(
                page.getDocument(), Layer.Type.TEXT, true);
        show.execute();
        assertTrue(page.getDocument().isLayerVisible(Layer.Type.TEXT));
        show.undo();
        assertFalse(page.getDocument().isLayerVisible(Layer.Type.TEXT));
        // Documento nulo no lanza excepciones
        new ToggleLayerVisibilityCommand(null, Layer.Type.TEXT, false).execute();
        new ToggleLayerVisibilityCommand(null, Layer.Type.TEXT, false).undo();
    }
}
