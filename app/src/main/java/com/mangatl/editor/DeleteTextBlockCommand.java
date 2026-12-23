package com.mangatl.editor;

import com.mangatl.models.Bubble;
import com.mangatl.models.Page;

/**
 * DeleteTextBlockCommand elimina un bloque de texto y permite restaurarlo en su posicion.
 */
public class DeleteTextBlockCommand implements EditorCommand {

    private final Page page;
    private final Bubble bubble;
    private int removedIndex = -1;

    /**
     * Crea el comando para eliminar un bloque.
     * @param page pagina origen
     * @param bubble bloque a eliminar
     */
    public DeleteTextBlockCommand(Page page, Bubble bubble) {
        this.page = page;
        this.bubble = bubble;
    }

    @Override
    public void execute() {
        if (page == null || bubble == null) {
            return;
        }
        removedIndex = -1;
        for (int i = 0; i < page.getBubbles().size(); i++) {
            if (page.getBubbles().get(i) == bubble) {
                removedIndex = i;
                page.getBubbles().remove(i);
                return;
            }
        }
    }

    @Override
    public void undo() {
        if (page == null || bubble == null) {
            return;
        }
        int index = removedIndex >= 0 && removedIndex <= page.getBubbles().size()
                ? removedIndex : page.getBubbles().size();
        page.getBubbles().add(index, bubble);
    }

    @Override
    public String description() {
        return "Delete text block";
    }
}
