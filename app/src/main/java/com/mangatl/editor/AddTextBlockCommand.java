package com.mangatl.editor;

import com.mangatl.models.Bubble;
import com.mangatl.models.Page;

/**
 * AddTextBlockCommand anade un bloque de texto (Bubble) a una pagina y permite deshacerlo.
 */
public class AddTextBlockCommand implements EditorCommand {

    private final Page page;
    private final Bubble bubble;

    /**
     * Crea el comando para agregar un bloque al final de la pagina.
     * @param page pagina destino
     * @param bubble bloque a agregar
     */
    public AddTextBlockCommand(Page page, Bubble bubble) {
        this.page = page;
        this.bubble = bubble;
    }

    @Override
    public void execute() {
        // Evitamos duplicados por identidad
        if (page != null && bubble != null && !containsIdentity(page, bubble)) {
            page.getBubbles().add(bubble);
        }
    }

    @Override
    public void undo() {
        if (page != null && bubble != null) {
            page.getBubbles().removeIf(item -> item == bubble);
        }
    }

    @Override
    public String description() {
        return "Add text block";
    }

    /**
     * Comprueba si la pagina contiene exactamente la instancia indicada.
     * @param page pagina
     * @param target bloque
     * @return true si ya existe
     */
    private static boolean containsIdentity(Page page, Bubble target) {
        for (Bubble item : page.getBubbles()) {
            if (item == target) {
                return true;
            }
        }
        return false;
    }
}
