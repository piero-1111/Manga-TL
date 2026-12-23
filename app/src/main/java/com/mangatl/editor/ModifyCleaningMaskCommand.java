package com.mangatl.editor;

import com.mangatl.models.CleaningMask;
import com.mangatl.models.PageDocument;

/**
 * ModifyCleaningMaskCommand agrega, reemplaza o elimina una mascara de limpieza.
 * Los cambios se guardan como snapshots compactos de la mascara (sin imagenes).
 */
public class ModifyCleaningMaskCommand implements EditorCommand {

    private final PageDocument document;
    private final CleaningMask oldMask;
    private final CleaningMask newMask;
    private int oldIndex = -1;

    /**
     * Crea el comando de modificacion de mascara.
     * @param document documento de pagina
     * @param oldMask mascara anterior (null si se agrega)
     * @param newMask mascara nueva (null si se elimina)
     */
    public ModifyCleaningMaskCommand(PageDocument document, CleaningMask oldMask, CleaningMask newMask) {
        this.document = document;
        this.oldMask = oldMask != null ? oldMask.copy() : null;
        this.newMask = newMask != null ? newMask.copy() : null;
    }

    @Override
    public void execute() {
        if (document == null) {
            return;
        }
        if (oldMask != null) {
            oldIndex = findMaskIndex(oldMask.getId());
            if (oldIndex >= 0) {
                document.getCleaningMasks().remove(oldIndex);
            }
        }
        if (newMask != null) {
            if (oldIndex >= 0 && oldIndex <= document.getCleaningMasks().size()) {
                document.getCleaningMasks().add(oldIndex, newMask.copy());
            } else {
                document.getCleaningMasks().add(newMask.copy());
            }
        }
    }

    @Override
    public void undo() {
        if (document == null) {
            return;
        }
        // Quitamos la mascara nueva y restauramos la anterior en su posicion
        if (newMask != null) {
            int index = findMaskIndex(newMask.getId());
            if (index >= 0) {
                document.getCleaningMasks().remove(index);
            }
        }
        if (oldMask != null) {
            int insertAt = oldIndex >= 0 && oldIndex <= document.getCleaningMasks().size()
                    ? oldIndex : document.getCleaningMasks().size();
            document.getCleaningMasks().add(insertAt, oldMask.copy());
        }
    }

    private int findMaskIndex(String id) {
        for (int i = 0; i < document.getCleaningMasks().size(); i++) {
            CleaningMask mask = document.getCleaningMasks().get(i);
            if (mask != null && id != null && id.equals(mask.getId())) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public String description() {
        return "Modify cleaning mask";
    }
}
