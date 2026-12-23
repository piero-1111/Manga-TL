package com.mangatl.editor;

import com.mangatl.models.Bubble;

/**
 * EditTextCommand cambia el texto traducido de un bloque conservando el estado
 * de edicion manual para poder deshacer exactamente.
 */
public class EditTextCommand implements EditorCommand {

    private final Bubble bubble;
    private final String oldText;
    private final String newText;
    private final boolean oldEdited;
    private final boolean newEdited;

    /**
     * Crea el comando de edicion de texto.
     * @param bubble bloque objetivo
     * @param oldText texto anterior
     * @param newText texto nuevo
     * @param oldEdited flag editedByUser anterior
     * @param newEdited flag editedByUser nuevo
     */
    public EditTextCommand(Bubble bubble, String oldText, String newText,
                           boolean oldEdited, boolean newEdited) {
        this.bubble = bubble;
        this.oldText = oldText;
        this.newText = newText;
        this.oldEdited = oldEdited;
        this.newEdited = newEdited;
    }

    @Override
    public void execute() {
        if (bubble != null) {
            bubble.setTranslatedText(newText);
            bubble.setEditedByUser(newEdited);
        }
    }

    @Override
    public void undo() {
        if (bubble != null) {
            bubble.setTranslatedText(oldText);
            bubble.setEditedByUser(oldEdited);
        }
    }

    @Override
    public String description() {
        return "Edit text";
    }
}
