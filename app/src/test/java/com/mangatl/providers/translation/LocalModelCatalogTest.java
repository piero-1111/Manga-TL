package com.mangatl.providers.translation;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas del catalogo de modelos locales gratuitos recomendados.
 */
class LocalModelCatalogTest {

    @Test
    void catalogHasUniqueModelsAndOneRecommended() {
        // Debe existir al menos una recomendacion con identificadores unicos
        List<LocalModelInfo> models = LocalModelCatalog.recommended();
        assertFalse(models.isEmpty());
        Set<String> ids = new HashSet<>();
        int recommendedCount = 0;
        for (LocalModelInfo info : models) {
            assertTrue(ids.add(info.getId()), "Identificador duplicado: " + info.getId());
            assertNotNull(info.getDisplayName());
            assertNotNull(info.getSizeLabel());
            assertNotNull(info.getDescription());
            if (info.isRecommended()) {
                recommendedCount++;
            }
        }
        assertEquals(1, recommendedCount);
        // El catalogo es inmutable
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> models.add(new LocalModelInfo("x", "X", "1 GB", "x", false)));
    }

    @Test
    void defaultModelIsRecommendedAndFindable() {
        // El modelo por defecto de la aplicacion debe estar en el catalogo
        LocalModelInfo info = LocalModelCatalog.find(LocalModelCatalog.DEFAULT_MODEL_ID);
        assertNotNull(info);
        assertTrue(info.isRecommended());
        assertNull(LocalModelCatalog.find("modelo-inexistente"));
        assertNull(LocalModelCatalog.find(null));
    }

    @Test
    void localModelInfoToStringShowsSizeAndRecommendation() {
        // La representacion usada en el ComboBox muestra nombre, tamano y marca
        LocalModelInfo info = LocalModelCatalog.find("qwen2.5:7b");
        String text = info.toString();
        assertTrue(text.contains("Qwen 2.5 7B"));
        assertTrue(text.contains("Recommended"));
        assertTrue(text.contains("GB"));
    }
}
