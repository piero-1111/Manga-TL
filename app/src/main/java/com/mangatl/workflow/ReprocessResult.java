package com.mangatl.workflow;

import com.mangatl.models.Page;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ReprocessResult agrupa el resultado de reprocesar una pagina: la nueva
 * pagina, los bloques protegidos conservados y los conflictos detectados.
 */
public final class ReprocessResult {

    // Pagina reprocesada lista para reemplazar a la anterior
    private final Page page;
    // Cantidad de bloques existentes conservados sin cambios
    private final int preservedBlocks;
    // Cantidad de bloques nuevos traducidos en esta pasada
    private final int newlyTranslated;
    // Descripcion legible de conflictos OCR frente a texto conservado
    private final List<String> conflicts;

    /**
     * Crea el resultado del reprocesamiento.
     * @param page pagina resultante
     * @param preservedBlocks bloques protegidos conservados
     * @param newlyTranslated bloques nuevos traducidos
     * @param conflicts conflictos detectados
     */
    public ReprocessResult(Page page, int preservedBlocks, int newlyTranslated, List<String> conflicts) {
        this.page = page;
        this.preservedBlocks = preservedBlocks;
        this.newlyTranslated = newlyTranslated;
        List<String> copy = new ArrayList<>();
        if (conflicts != null) {
            copy.addAll(conflicts);
        }
        this.conflicts = Collections.unmodifiableList(copy);
    }

    /**
     * Devuelve la pagina reprocesada.
     * @return pagina nueva
     */
    public Page getPage() {
        return page;
    }

    /**
     * Devuelve cuantos bloques se conservaron sin sobrescribir.
     * @return cantidad conservada
     */
    public int getPreservedBlocks() {
        return preservedBlocks;
    }

    /**
     * Devuelve cuantos bloques nuevos se tradujeron.
     * @return cantidad traducida
     */
    public int getNewlyTranslated() {
        return newlyTranslated;
    }

    /**
     * Devuelve los conflictos entre OCR nuevo y bloques protegidos.
     * @return lista inmutable de mensajes
     */
    public List<String> getConflicts() {
        return conflicts;
    }
}
