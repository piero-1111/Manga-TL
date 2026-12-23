package com.mangatl.editor;

import com.mangatl.models.PageDocument;
import com.mangatl.models.Region;

/**
 * AddRegionCommand agrega una region manual al documento de pagina.
 */
public class AddRegionCommand implements EditorCommand {

    private final PageDocument document;
    private final Region region;

    /**
     * Crea el comando para agregar una region.
     * @param document documento de pagina
     * @param region region a agregar
     */
    public AddRegionCommand(PageDocument document, Region region) {
        this.document = document;
        this.region = region;
    }

    @Override
    public void execute() {
        if (document != null && region != null && !containsIdentity()) {
            document.getRegions().add(region);
        }
    }

    @Override
    public void undo() {
        if (document != null && region != null) {
            document.getRegions().removeIf(item -> item == region);
        }
    }

    private boolean containsIdentity() {
        for (Region item : document.getRegions()) {
            if (item == region) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String description() {
        return "Add region";
    }
}
