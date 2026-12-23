package com.mangatl.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Layer;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.exceptions.ProjectException;
import com.mangatl.models.Project;
import com.mangatl.models.ProjectSummary;
import com.mangatl.models.Region;
import com.mangatl.models.WorkflowStage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de persistencia de ProjectStore: roundtrip v2 completo, aislamiento
 * de instantaneas, migracion v1 con respaldo, corrupcion y escritura atomica.
 */
class ProjectStoreTest {

    private BufferedImage solid(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(color);
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        return image;
    }

    private Project sampleProject(String id) {
        Project project = new Project("Proyecto " + id, "manga.cbz", "C:/tmp/manga.cbz", List.of());
        project.setId(id);
        project.setSourceLanguage("ja");
        project.setTargetLanguage("es");
        project.setCurrentPageIndex(0);
        project.putGlossaryEntry("kage", "sombra");
        project.putGlossaryEntry("hokage", "lider");

        Page page = new Page(0, solid(40, 30, Color.RED), solid(40, 30, Color.BLUE), List.of());
        page.setState(PageState.EDITED);
        Bubble bubble = new Bubble("b1", 5, 6, 20, 12, "origen", "traduccion", true, true);
        bubble.setVisible(false);
        bubble.setState(BlockState.MANUAL_EDITED);
        bubble.getStyle().setFontSize(24);
        bubble.getStyle().setBold(false);
        bubble.getStyle().setItalic(true);
        bubble.getStyle().setColor("#112233");
        bubble.getStyle().setRotation(12.5);
        bubble.getStyle().setHorizontalAlignment("left");
        page.getBubbles().add(bubble);

        page.getDocument().findLayer(Layer.Type.CLEANING).setVisible(false);
        CleaningMask mask = new CleaningMask("mask-1", new Region("region-mask", 2, 3, 15, 10), "manual");
        mask.setType("brush");
        mask.setState("APPLIED");
        mask.setRelatedBlockId("b1");
        mask.putParameter("radius", "9");
        mask.getRegion().setPolygon(List.of(new double[]{2, 3}, new double[]{10, 3}, new double[]{10, 8}));
        page.getDocument().getCleaningMasks().add(mask);
        Region manualRegion = new Region("region-manual", 1, 1, 12, 12);
        manualRegion.setPolygon(List.of(new double[]{1, 1}, new double[]{13, 1}, new double[]{13, 13}));
        page.getDocument().getRegions().add(manualRegion);
        page.getMetadata().setProvider("TestProvider");
        page.getMetadata().setState(WorkflowStage.MANUAL_EDITED.name());
        page.getMetadata().setNote("nota de prueba");
        page.getMetadata().setTimestamp(123456789L);

        project.getPages().add(page);
        return project;
    }

    @Test
    void saveAndLoadRoundTripsV2DocumentBubblesLayersMasksAndGlossary(@TempDir Path tempDir) throws Exception {
        ProjectStore store = new ProjectStore(tempDir);
        Project project = sampleProject("proj1");
        store.save(project);

        Project loaded = store.load("proj1");
        assertEquals(2, loaded.getSchemaVersion());
        assertEquals("proj1", loaded.getId());
        assertEquals("Proyecto proj1", loaded.getName());
        assertEquals("manga.cbz", loaded.getSourceFileName());
        assertEquals("ja", loaded.getSourceLanguage());
        assertEquals("es", loaded.getTargetLanguage());
        assertEquals("sombra", loaded.getGlossary().get("kage"));
        assertEquals("lider", loaded.getGlossary().get("hokage"));
        assertEquals(1, loaded.getPages().size());

        Page page = loaded.getPages().get(0);
        assertEquals(0, page.getIndex());
        assertEquals(PageState.EDITED, page.getState());
        assertNotNull(page.getOriginalImage());
        assertNotNull(page.getCleanedImage());
        assertEquals(40, page.getOriginalImage().getWidth());
        assertEquals(30, page.getOriginalImage().getHeight());
        assertEquals(Color.RED.getRGB(), page.getOriginalImage().getRGB(0, 0));
        assertEquals(Color.BLUE.getRGB(), page.getCleanedImage().getRGB(0, 0));
        assertEquals("TestProvider", page.getMetadata().getProvider());
        assertEquals(WorkflowStage.MANUAL_EDITED.name(), page.getMetadata().getState());
        assertEquals("nota de prueba", page.getMetadata().getNote());
        assertEquals(123456789L, page.getMetadata().getTimestamp());

        assertEquals(1, page.getBubbles().size());
        Bubble bubble = page.getBubbles().get(0);
        assertEquals("b1", bubble.getId());
        assertEquals(5, bubble.getX());
        assertEquals(6, bubble.getY());
        assertEquals(20, bubble.getWidth());
        assertEquals(12, bubble.getHeight());
        assertEquals("origen", bubble.getOriginalText());
        assertEquals("traduccion", bubble.getTranslatedText());
        assertTrue(bubble.isEditedByUser());
        assertTrue(bubble.isManual());
        assertFalse(bubble.isVisible());
        assertEquals(BlockState.MANUAL_EDITED, bubble.getState());
        assertEquals(24, bubble.getStyle().getFontSize());
        assertFalse(bubble.getStyle().isBold());
        assertTrue(bubble.getStyle().isItalic());
        assertEquals("#112233", bubble.getStyle().getColor());
        assertEquals(12.5, bubble.getStyle().getRotation(), 1e-9);
        assertEquals("left", bubble.getStyle().getHorizontalAlignment());

        assertFalse(page.getDocument().isLayerVisible(Layer.Type.CLEANING));
        assertTrue(page.getDocument().isLayerVisible(Layer.Type.TEXT));
        assertEquals(1, page.getCleaningMasks().size());
        CleaningMask mask = page.getCleaningMasks().get(0);
        assertEquals("mask-1", mask.getId());
        assertEquals("brush", mask.getType());
        assertEquals("APPLIED", mask.getState());
        assertEquals("MANUAL", mask.getOrigin());
        assertEquals("b1", mask.getRelatedBlockId());
        assertEquals("9", mask.getParameters().get("radius"));
        assertEquals(3, mask.getRegion().getPolygon().size());
        assertEquals(2.0, mask.getRegion().getX(), 1e-9);
        assertEquals(3.0, mask.getRegion().getY(), 1e-9);
        assertEquals(15.0, mask.getRegion().getWidth(), 1e-9);
        assertEquals(10.0, mask.getRegion().getHeight(), 1e-9);

        boolean manualRegionFound = false;
        for (Region region : page.getDocument().getRegions()) {
            if ("region-manual".equals(region.getId())) {
                manualRegionFound = true;
                assertEquals(3, region.getPolygon().size());
            }
        }
        assertTrue(manualRegionFound);
        assertEquals(1, page.getDocument().getTextBlocks().size());
        assertEquals("b1", page.getDocument().getTextBlocks().get(0).getId());
    }

    @Test
    void snapshotIsDeepCopyAndNullSafe() {
        Project original = sampleProject("proj2");
        Project snapshot = ProjectStore.snapshot(original);
        assertNotNull(snapshot);
        assertEquals(original.getId(), snapshot.getId());
        assertTrue(ProjectStore.snapshot(null) == null);
        // Mutamos el proyecto original en todas las estructuras anidadas
        original.putGlossaryEntry("nuevo", "cambio");
        original.getPages().get(0).getBubbles().get(0).setTranslatedText("mutado");
        original.getPages().get(0).getBubbles().get(0).getStyle().setFontSize(99);
        original.getPages().get(0).getCleaningMasks().get(0).putParameter("radius", "100");
        original.getPages().get(0).getDocument().findLayer(Layer.Type.TEXT).setVisible(false);
        original.getPages().get(0).getMetadata().setNote("mutada");
        // La instantanea no cambia
        assertEquals("traduccion", snapshot.getPages().get(0).getBubbles().get(0).getTranslatedText());
        assertEquals(24, snapshot.getPages().get(0).getBubbles().get(0).getStyle().getFontSize());
        assertEquals("9", snapshot.getPages().get(0).getCleaningMasks().get(0).getParameters().get("radius"));
        assertTrue(snapshot.getPages().get(0).getDocument().isLayerVisible(Layer.Type.TEXT));
        assertEquals("nota de prueba", snapshot.getPages().get(0).getMetadata().getNote());
        assertFalse(snapshot.getGlossary().containsKey("nuevo"));
    }

    @Test
    void v1ProjectIsMigratedToV2WithBackup(@TempDir Path tempDir) throws Exception {
        ProjectStore store = new ProjectStore(tempDir);
        Project project = sampleProject("legacy1");
        store.save(project);
        Path projectFile = tempDir.resolve("legacy1").resolve("project.json");
        ObjectMapper mapper = new ObjectMapper();
        // Convertimos el JSON guardado a un formato v1 sin nodo "document"
        ObjectNode root = (ObjectNode) mapper.readTree(Files.readString(projectFile, StandardCharsets.UTF_8));
        root.put("version", 1);
        root.put("schemaVersion", 1);
        root.remove("glossary");
        ObjectNode pageNode = (ObjectNode) root.get("pages").get(0);
        pageNode.remove("document");
        Files.writeString(projectFile, mapper.writeValueAsString(root), StandardCharsets.UTF_8);

        Project migrated = store.load("legacy1");
        assertEquals(2, migrated.getSchemaVersion());
        assertEquals(1, migrated.getPages().size());
        Page page = migrated.getPages().get(0);
        assertEquals(1, page.getBubbles().size());
        Bubble bubble = page.getBubbles().get(0);
        assertEquals("b1", bubble.getId());
        assertEquals("traduccion", bubble.getTranslatedText());
        assertEquals(BlockState.MANUAL_EDITED, bubble.getState());
        assertEquals(24, bubble.getStyle().getFontSize());
        assertTrue(page.getDocument().isLayerVisible(Layer.Type.TEXT));
        assertEquals(1, page.getDocument().getTextBlocks().size());
        // Se crea respaldo del JSON original y el archivo queda reescrito en v2
        Path backup = tempDir.resolve("legacy1").resolve("project.json.v1.bak");
        assertTrue(Files.isRegularFile(backup));
        ObjectNode rewritten = (ObjectNode) mapper.readTree(
                Files.readString(projectFile, StandardCharsets.UTF_8));
        assertEquals(2, rewritten.get("schemaVersion").asInt());
        assertTrue(rewritten.get("pages").get(0).has("document"));

        // Una segunda carga ya no necesita migrar y devuelve los mismos datos
        Project reloaded = store.load("legacy1");
        assertEquals("traduccion", reloaded.getPages().get(0).getBubbles().get(0).getTranslatedText());
    }

    @Test
    void corruptInvalidAndMissingProjectsFailCleanly(@TempDir Path tempDir) throws Exception {
        ProjectStore store = new ProjectStore(tempDir);
        assertThrows(ProjectException.class, () -> store.save(null));
        assertThrows(ProjectException.class, () -> store.load(null));
        assertThrows(ProjectException.class, () -> store.load("   "));
        assertThrows(ProjectException.class, () -> store.load("../fuera"));
        assertThrows(ProjectException.class, () -> store.load("no-existe"));

        Path badDir = tempDir.resolve("corrupto");
        Files.createDirectories(badDir);
        Files.writeString(badDir.resolve("project.json"), "{ esto no es json", StandardCharsets.UTF_8);
        assertThrows(ProjectException.class, () -> store.load("corrupto"));
    }

    @Test
    void missingOriginalImageIsRecoveredWithPlaceholder(@TempDir Path tempDir) throws Exception {
        ProjectStore store = new ProjectStore(tempDir);
        store.save(sampleProject("missing1"));
        Path original = tempDir.resolve("missing1").resolve("pages").resolve("page_0001_original.png");
        Files.delete(original);
        Project loaded = store.load("missing1");
        Page page = loaded.getPages().get(0);
        assertNotNull(page.getOriginalImage());
        assertEquals(800, page.getOriginalImage().getWidth());
        assertEquals(1200, page.getOriginalImage().getHeight());
        assertTrue(page.getMetadata().getNote().toLowerCase().contains("missing"));
        assertEquals(1, page.getBubbles().size());
    }

    @Test
    void atomicSaveLeavesValidJsonWithoutTemporaryFilesAndListsSummaries(@TempDir Path tempDir) throws Exception {
        ProjectStore store = new ProjectStore(tempDir);
        Project project = sampleProject("atomic1");
        store.save(project);
        project.getPages().get(0).getBubbles().get(0).setTranslatedText("segunda version");
        store.save(project);
        Path projectFile = tempDir.resolve("atomic1").resolve("project.json");
        ObjectMapper mapper = new ObjectMapper();
        assertTrue(mapper.readTree(Files.readString(projectFile, StandardCharsets.UTF_8)).isObject());
        try (Stream<Path> files = Files.list(tempDir.resolve("atomic1"))) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")));
        }
        Project reloaded = store.load("atomic1");
        assertEquals("segunda version", reloaded.getPages().get(0).getBubbles().get(0).getTranslatedText());

        // Un proyecto pendiente no cuenta como traducido en el resumen
        Project pending = new Project("Pendiente", "p.png", "", List.of(new Page(0, solid(10, 10, Color.WHITE))));
        pending.setId("pending1");
        store.save(pending);
        List<ProjectSummary> summaries = store.listSummaries();
        assertEquals(2, summaries.size());
        boolean foundAtomic = false;
        boolean foundPending = false;
        for (ProjectSummary summary : summaries) {
            if ("atomic1".equals(summary.getId())) {
                foundAtomic = true;
                assertEquals(1, summary.getPageCount());
                assertEquals(1, summary.getTranslatedPages());
            }
            if ("pending1".equals(summary.getId())) {
                foundPending = true;
                assertEquals(0, summary.getTranslatedPages());
            }
        }
        assertTrue(foundAtomic);
        assertTrue(foundPending);
        store.delete("pending1");
        assertEquals(1, store.listSummaries().size());
        assertThrows(ProjectException.class, () -> store.load("pending1"));
    }
}

