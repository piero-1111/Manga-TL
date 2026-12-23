package com.mangatl.models;

import java.util.ArrayList;
import java.util.List;

/**
 * BubbleDocumentAdapter convierte explicitamente entre el modelo legado Bubble
 * y el modelo editable TextBlock/Region/PageDocument conservando IDs y flags.
 */
public final class BubbleDocumentAdapter {

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private BubbleDocumentAdapter() {
        // No se instancia
    }

    /**
     * Convierte un Bubble en un TextBlock editable sin crear mascaras de limpieza.
     * @param bubble globo de origen
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @return bloque de texto equivalente
     */
    public static TextBlock toTextBlock(Bubble bubble, String sourceLanguage, String targetLanguage) {
        // Un globo nulo se representa como bloque vacio
        TextBlock block = new TextBlock();
        if (bubble == null) {
            return block;
        }
        // Conservamos identidad, geometria, textos y flags de compatibilidad
        block.setId(bubble.getId() != null && !bubble.getId().trim().isEmpty()
                ? bubble.getId() : "block-" + java.util.UUID.randomUUID());
        block.setOriginalText(bubble.getOriginalText());
        block.setTranslatedText(bubble.getTranslatedText());
        block.setSourceLanguage(sourceLanguage);
        block.setTargetLanguage(targetLanguage);
        block.setRegion(toRegion(bubble));
        block.setManual(bubble.isManual());
        block.setEditedByUser(bubble.isEditedByUser());
        block.setStyle(bubble.getStyle() != null ? bubble.getStyle().copy() : new TextStyle());
        block.setVisible(bubble.isVisible());
        block.setType("unknown");
        // El estado editorial conserva el estado explicito del bloque legado
        if (bubble.getState() != null && bubble.getState() != BlockState.DETECTED) {
            block.setState(bubble.getState().name());
        } else if (bubble.isEditedByUser()) {
            block.setState(BlockState.MANUAL_EDITED.name());
        } else if (bubble.getTranslatedText() != null && !bubble.getTranslatedText().trim().isEmpty()) {
            block.setState(BlockState.TRANSLATED.name());
        } else if (bubble.getOriginalText() != null && !bubble.getOriginalText().trim().isEmpty()) {
            block.setState(BlockState.DETECTED.name());
        } else {
            block.setState(BlockState.TRANSLATION_PENDING.name());
        }
        return block;
    }

    /**
     * Convierte un TextBlock en Bubble conservando ID, coordenadas, textos y flags.
     * @param block bloque de origen
     * @return globo equivalente
     */
    public static Bubble toBubble(TextBlock block) {
        // Un bloque nulo devuelve un globo vacio
        Bubble bubble = new Bubble();
        if (block == null) {
            return bubble;
        }
        // Redondeamos la geometria a pixeles enteros del modelo legado
        Region region = block.getRegion() != null ? block.getRegion() : new Region();
        int x = (int) Math.max(0, Math.round(region.getX()));
        int y = (int) Math.max(0, Math.round(region.getY()));
        int width = (int) Math.max(1, Math.round(region.getWidth()));
        int height = (int) Math.max(1, Math.round(region.getHeight()));
        bubble.setId(block.getId());
        bubble.setX(x);
        bubble.setY(y);
        bubble.setWidth(width);
        bubble.setHeight(height);
        bubble.setOriginalText(block.getOriginalText());
        bubble.setTranslatedText(block.getTranslatedText());
        bubble.setEditedByUser(block.isEditedByUser());
        bubble.setManual(block.isManual());
        bubble.setVisible(block.isVisible());
        bubble.setStyle(block.getStyle() != null ? block.getStyle().copy() : new TextStyle());
        try {
            bubble.setState(BlockState.valueOf(block.getState()));
        } catch (IllegalArgumentException e) {
            // Estados antiguos ("EDITED", "PENDING") se traducen a los valores actuales
            bubble.setState(mapLegacyBlockState(block));
        }
        return bubble;
    }

    /**
     * Crea la Region rectangular asociada a un Bubble.
     * @param bubble globo de origen
     * @return region con id derivado estable
     */
    public static Region toRegion(Bubble bubble) {
        // La region usa el id del globo con sufijo para no confundirla con la mascara
        Region region = new Region();
        if (bubble == null) {
            return region;
        }
        String id = bubble.getId() != null ? bubble.getId() + "-region" : null;
        Region result = new Region(id, bubble.getX(), bubble.getY(),
                Math.max(1, bubble.getWidth()), Math.max(1, bubble.getHeight()));
        return result;
    }

    /**
     * Convierte un estado textual antiguo o desconocido en un BlockState seguro.
     * @param block bloque con estado textual
     * @return estado equivalente
     */
    private static BlockState mapLegacyBlockState(TextBlock block) {
        String state = block.getState() == null ? "" : block.getState().trim().toUpperCase();
        if ("EDITED".equals(state) || block.isEditedByUser()) {
            return BlockState.MANUAL_EDITED;
        }
        if ("PENDING".equals(state)) {
            return BlockState.TRANSLATION_PENDING;
        }
        if (block.getTranslatedText() != null && !block.getTranslatedText().trim().isEmpty()) {
            return BlockState.TRANSLATED;
        }
        if (block.getOriginalText() != null && !block.getOriginalText().trim().isEmpty()) {
            return BlockState.DETECTED;
        }
        return BlockState.TRANSLATION_PENDING;
    }

    /**
     * Sincroniza el contenido del documento de pagina con la lista de globos actual.
     * Conserva capas, mascaras y metadatos existentes; reemplaza bloques y regiones.
     * @param document documento destino
     * @param pageIndex indice de la pagina
     * @param bubbles globos actuales de la pagina
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     */
    public static void syncDocument(PageDocument document, int pageIndex,
                                    List<Bubble> bubbles, String sourceLanguage, String targetLanguage) {
        // Protegemos documentos nulos
        if (document == null) {
            return;
        }
        document.setPageId("page-" + (pageIndex + 1));
        document.getTextBlocks().clear();
        // Conservamos regiones manuales (ids "region-*") y regeneramos las asociadas a globos
        List<Region> preservedRegions = new ArrayList<>();
        for (Region region : document.getRegions()) {
            if (region != null && region.getId() != null && region.getId().startsWith("region-")) {
                preservedRegions.add(region.copy());
            }
        }
        document.getRegions().clear();
        document.getRegions().addAll(preservedRegions);
        if (bubbles != null) {
            for (Bubble bubble : bubbles) {
                if (bubble == null) {
                    continue;
                }
                TextBlock block = toTextBlock(bubble, sourceLanguage, targetLanguage);
                document.getTextBlocks().add(block);
                document.getRegions().add(block.getRegion().copy());
            }
        }
        document.setUpdatedAt(System.currentTimeMillis());
    }

    /**
     * Aplica un documento editable a una pagina, reconstruyendo sus globos y recursos.
     * @param page pagina destino
     * @param document documento de origen
     */
    public static void applyDocumentToPage(Page page, PageDocument document) {
        // Protegemos entradas nulas para no romper la carga
        if (page == null || document == null) {
            return;
        }
        List<Bubble> bubbles = new ArrayList<>();
        for (TextBlock block : document.getTextBlocks()) {
            if (block != null) {
                bubbles.add(toBubble(block));
            }
        }
        page.setBubbles(bubbles);
        page.setLayers(document.getLayers());
        page.setCleaningMasks(document.getCleaningMasks());
        page.setMetadata(document.getProcessingMetadata());
        page.setDocumentWithoutSync(document.copy());
    }
}
