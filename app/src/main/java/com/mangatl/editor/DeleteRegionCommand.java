package com.mangatl.editor;

import com.mangatl.models.PageDocument;
import com.mangatl.models.Region;

/**
 * DeleteRegionCommand elimina una region del documento y puede restaurarla.
 */
public class DeleteRegionCommand implements EditorCommand {

    private final PageDocument document;
    private final Region region;
    private int removedIndex = -1;

    /**
     * Crea el comando para eliminar una region.
     * @param document documento de pagina
     * @param region region a eliminar
     */
    public DeleteRegionCommand(PageDocument document, Region region) {
        this.document = document;
        this.region = region;
    }

    @Override
    public void execute() {
        if (document == null || region == null) {
            return;
        }
        removedIndex = -1;
        for (int i = 0; i < document.getRegions().size(); i++) {
            if (document.getRegions().get(i) == region) {
                removedIndex = i;
                document.getRegions().remove(i);
                return;
            }
        }
    }

    @Override
    public void undo() {
        if (document == null || region == null) {
            return;
        }
        int index = removedIndex >= 0 && removedIndex <= document.getRegions().size()
                ? removedIndex : document.getRegions().size();
        document.getRegions().add(index, region);
    }

    @Override
    public String description() {
        return "Delete region";
    }
}
