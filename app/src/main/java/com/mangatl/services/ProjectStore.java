package com.mangatl.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mangatl.config.AppConfig;
import com.mangatl.exceptions.ProjectException;
import com.mangatl.models.Bubble;
import com.mangatl.models.BubbleDocumentAdapter;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Layer;
import com.mangatl.models.Page;
import com.mangatl.models.PageDocument;
import com.mangatl.models.PageState;
import com.mangatl.models.ProcessingMetadata;
import com.mangatl.models.Project;
import com.mangatl.models.ProjectSummary;
import com.mangatl.models.Region;
import com.mangatl.models.TextBlock;
import com.mangatl.models.TextStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * ProjectStore guarda y recupera proyectos de traduccion en disco.
 * El formato actual (schemaVersion 2) incluye documentos editables con bloques,
 * regiones, estilos, capas y mascaras. Los proyectos v1 se leen, se respaldan
 * antes de migrar y se reescriben de forma atomica manteniendo textos e IDs.
 */
public class ProjectStore {

    // Logger para registrar guardados, cargas, migraciones y proyectos corruptos
    private static final Logger logger = LoggerFactory.getLogger(ProjectStore.class);
    // Nombre del archivo de metadatos dentro de cada proyecto
    private static final String PROJECT_FILE = "project.json";
    // Version actual del formato de proyecto
    private static final int FORMAT_VERSION = Project.CURRENT_SCHEMA_VERSION;
    // Carpeta raiz donde se almacenan todos los proyectos
    private final Path projectsDir;
    // Mapper JSON reutilizable
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Crea el almacen usando la carpeta configurada en AppConfig.
     */
    public ProjectStore() {
        // Leemos la ubicacion configurada por el usuario
        this(AppConfig.get().getProjectsDir());
    }

    /**
     * Crea el almacen en una carpeta concreta (util para pruebas).
     * @param projectsDir carpeta raiz de proyectos
     */
    public ProjectStore(Path projectsDir) {
        // Normalizamos la ruta para comparaciones y operaciones seguras
        this.projectsDir = (projectsDir != null ? projectsDir
                : AppConfig.get().getProjectsDir()).toAbsolutePath().normalize();
    }

    /**
     * Devuelve la carpeta raiz de proyectos.
     * @return ruta absoluta de la carpeta
     */
    public Path getProjectsDir() {
        // Expuesta para diagnostico y pruebas
        return projectsDir;
    }

    /**
     * Guarda un proyecto completo (metadatos, imagenes, documentos y globos) en disco.
     * La escritura del JSON es atomica para no corromper proyectos existentes.
     * @param project proyecto a guardar
     * @throws ProjectException si el proyecto es invalido o falla la escritura
     */
    public void save(Project project) throws ProjectException {
        // Validamos la entrada antes de tocar el disco
        if (project == null) {
            throw new ProjectException("no se puede guardar un proyecto nulo");
        }
        if (project.getId() == null || project.getId().trim().isEmpty()) {
            project.setId(null);
        }
        Path projectDir = resolveProjectDir(project.getId(), true);
        Path pagesDir = projectDir.resolve("pages");
        try {
            Files.createDirectories(pagesDir);
        } catch (IOException e) {
            throw new ProjectException("no se pudo crear la carpeta del proyecto: " + e.getMessage(), e);
        }

        // Sello de tiempo y version de esquema actual
        project.setUpdatedAt(System.currentTimeMillis());
        project.setSchemaVersion(FORMAT_VERSION);

        try {
            List<String> originalFiles = new ArrayList<>();
            List<String> cleanedFiles = new ArrayList<>();
            List<Page> pages = project.getPages();
            for (int i = 0; i < pages.size(); i++) {
                Page page = pages.get(i);
                if (page == null) {
                    originalFiles.add("");
                    cleanedFiles.add("");
                    continue;
                }
                String originalName = String.format("page_%04d_original.png", i + 1);
                String cleanedName = String.format("page_%04d_cleaned.png", i + 1);
                Path originalPath = pagesDir.resolve(originalName);
                Path cleanedPath = pagesDir.resolve(cleanedName);
                // La imagen original es inmutable: solo se escribe si aun no existe
                if (!Files.isRegularFile(originalPath)) {
                    writePngAtomic(originalPath, page.getOriginalImage());
                }
                if (page.getCleanedImage() != null) {
                    writePngAtomic(cleanedPath, page.getCleanedImage());
                    cleanedFiles.add(cleanedName);
                } else {
                    // Si la pagina dejo de estar procesada, retiramos la limpia anterior
                    Files.deleteIfExists(cleanedPath);
                    cleanedFiles.add("");
                }
                originalFiles.add(originalName);
            }

            ObjectNode root = buildProjectJson(project, originalFiles, cleanedFiles);
            Path target = projectDir.resolve(PROJECT_FILE);
            writeJsonAtomic(projectDir, target, root);
            logger.info("Proyecto guardado: {} ({} paginas, schema v{}) en {}", project.getName(),
                    project.getPages().size(), FORMAT_VERSION, projectDir);
        } catch (IOException e) {
            throw new ProjectException("no se pudo guardar el proyecto '" + project.getName()
                    + "': " + e.getMessage(), e);
        }
    }

    /**
     * Construye el JSON completo de un proyecto (formato v2).
     * @param project proyecto a serializar
     * @param originalFiles nombres de archivo original por pagina
     * @param cleanedFiles nombres de archivo limpio por pagina
     * @return nodo raiz JSON
     */
    private ObjectNode buildProjectJson(Project project, List<String> originalFiles, List<String> cleanedFiles) {
        ObjectNode root = mapper.createObjectNode();
        root.put("version", FORMAT_VERSION);
        root.put("schemaVersion", FORMAT_VERSION);
        root.put("id", project.getId());
        root.put("name", project.getName());
        root.put("sourceFileName", project.getSourceFileName());
        root.put("sourcePath", project.getSourcePath());
        root.put("sourceLanguage", project.getSourceLanguage());
        root.put("targetLanguage", project.getTargetLanguage());
        root.put("createdAt", project.getCreatedAt());
        root.put("updatedAt", project.getUpdatedAt());
        root.put("currentPageIndex", project.getCurrentPageIndex());
        ObjectNode glossaryNode = root.putObject("glossary");
        for (Map.Entry<String, String> entry : project.getGlossary().entrySet()) {
            glossaryNode.put(entry.getKey(), entry.getValue());
        }
        ArrayNode pagesArray = root.putArray("pages");
        List<Page> pages = project.getPages();
        for (int i = 0; i < pages.size(); i++) {
            Page page = pages.get(i);
            if (page == null) {
                continue;
            }
            String originalName = i < originalFiles.size() ? originalFiles.get(i) : "";
            String cleanedName = i < cleanedFiles.size() ? cleanedFiles.get(i) : "";
            // Sincronizamos el documento editable con los globos antes de serializar
            page.syncDocumentToBubbles(project.getSourceLanguage(), project.getTargetLanguage());
            ObjectNode pageNode = pagesArray.addObject();
            pageNode.put("index", page.getIndex());
            pageNode.put("state", page.getState() != null ? page.getState().name() : PageState.PENDING.name());
            pageNode.put("originalFile", originalName);
            pageNode.put("cleanedFile", cleanedName);
            pageNode.set("document", documentToJson(page.getDocument()));
            ArrayNode bubblesArray = pageNode.putArray("bubbles");
            for (Bubble bubble : page.getBubbles()) {
                if (bubble != null) {
                    bubblesArray.add(bubbleToJson(bubble));
                }
            }
        }
        return root;
    }

    /**
     * Serializa un documento de pagina completo.
     * @param document documento editable
     * @return nodo JSON del documento
     */
    private ObjectNode documentToJson(PageDocument document) {
        ObjectNode doc = mapper.createObjectNode();
        doc.put("id", document.getId());
        doc.put("schemaVersion", document.getSchemaVersion());
        doc.put("pageId", document.getPageId());
        doc.put("originalImageReference", document.getOriginalImageReference());
        ArrayNode layers = doc.putArray("layers");
        for (Layer layer : document.getLayers()) {
            if (layer == null) {
                continue;
            }
            ObjectNode node = layers.addObject();
            node.put("id", layer.getId());
            node.put("name", layer.getName());
            node.put("type", layer.getType() != null ? layer.getType().name() : Layer.Type.ORIGINAL.name());
            node.put("order", layer.getOrder());
            node.put("visible", layer.isVisible());
            node.put("locked", layer.isLocked());
        }
        ArrayNode blocks = doc.putArray("textBlocks");
        for (TextBlock block : document.getTextBlocks()) {
            if (block != null) {
                blocks.add(textBlockToJson(block));
            }
        }
        ArrayNode regions = doc.putArray("regions");
        for (Region region : document.getRegions()) {
            if (region != null) {
                regions.add(regionToJson(region));
            }
        }
        ArrayNode masks = doc.putArray("cleaningMasks");
        for (CleaningMask mask : document.getCleaningMasks()) {
            if (mask == null) {
                continue;
            }
            ObjectNode node = masks.addObject();
            node.put("id", mask.getId());
            node.set("region", regionToJson(mask.getRegion()));
            node.put("type", mask.getType());
            node.put("state", mask.getState());
            node.put("origin", mask.getOrigin());
            node.put("relatedBlockId", mask.getRelatedBlockId());
            ObjectNode params = node.putObject("parameters");
            for (Map.Entry<String, String> entry : mask.getParameters().entrySet()) {
                params.put(entry.getKey(), entry.getValue());
            }
        }
        doc.set("processingMetadata", metadataToJson(document.getProcessingMetadata()));
        doc.put("createdAt", document.getCreatedAt());
        doc.put("updatedAt", document.getUpdatedAt());
        return doc;
    }

    /**
     * Serializa un bloque de texto editable.
     * @param block bloque a serializar
     * @return nodo JSON
     */
    private ObjectNode textBlockToJson(TextBlock block) {
        ObjectNode node = mapper.createObjectNode();
        node.put("id", block.getId());
        node.put("originalText", block.getOriginalText());
        node.put("translatedText", block.getTranslatedText());
        node.put("sourceLanguage", block.getSourceLanguage());
        node.put("targetLanguage", block.getTargetLanguage());
        node.set("region", regionToJson(block.getRegion()));
        node.put("type", block.getType());
        node.put("state", block.getState());
        node.put("manual", block.isManual());
        node.put("editedByUser", block.isEditedByUser());
        node.put("sourceRegionId", block.getSourceRegionId());
        node.set("style", styleToJson(block.getStyle()));
        node.put("visible", block.isVisible());
        node.put("locked", block.isLocked());
        node.set("metadata", metadataToJson(block.getMetadata()));
        return node;
    }

    /**
     * Serializa una region rectangular con poligono opcional.
     * @param region region a serializar
     * @return nodo JSON
     */
    private ObjectNode regionToJson(Region region) {
        ObjectNode node = mapper.createObjectNode();
        node.put("id", region.getId());
        node.put("x", region.getX());
        node.put("y", region.getY());
        node.put("width", region.getWidth());
        node.put("height", region.getHeight());
        ArrayNode polygon = node.putArray("polygon");
        for (double[] point : region.getPolygon()) {
            ArrayNode pair = polygon.addArray();
            pair.add(point[0]);
            pair.add(point[1]);
        }
        return node;
    }

    /**
     * Serializa un estilo tipografico.
     * @param style estilo
     * @return nodo JSON
     */
    private ObjectNode styleToJson(TextStyle style) {
        TextStyle safe = style != null ? style : new TextStyle();
        ObjectNode node = mapper.createObjectNode();
        node.put("fontFamily", safe.getFontFamily());
        node.put("fontSize", safe.getFontSize());
        node.put("color", safe.getColor());
        node.put("bold", safe.isBold());
        node.put("italic", safe.isItalic());
        node.put("horizontalAlignment", safe.getHorizontalAlignment());
        node.put("verticalAlignment", safe.getVerticalAlignment());
        node.put("lineSpacing", safe.getLineSpacing());
        node.put("letterSpacing", safe.getLetterSpacing());
        node.put("padding", safe.getPadding());
        node.put("rotation", safe.getRotation());
        return node;
    }

    /**
     * Serializa metadatos de procesamiento.
     * @param metadata metadatos
     * @return nodo JSON
     */
    private ObjectNode metadataToJson(ProcessingMetadata metadata) {
        ProcessingMetadata safe = metadata != null ? metadata : new ProcessingMetadata();
        ObjectNode node = mapper.createObjectNode();
        node.put("provider", safe.getProvider());
        node.put("timestamp", safe.getTimestamp());
        node.put("state", safe.getState());
        node.put("note", safe.getNote());
        return node;
    }

    /**
     * Serializa un globo legado (compatibilidad con versiones anteriores).
     * @param bubble globo
     * @return nodo JSON
     */
    private ObjectNode bubbleToJson(Bubble bubble) {
        ObjectNode node = mapper.createObjectNode();
        node.put("id", bubble.getId());
        node.put("x", bubble.getX());
        node.put("y", bubble.getY());
        node.put("width", bubble.getWidth());
        node.put("height", bubble.getHeight());
        if (bubble.getOriginalText() == null) {
            node.putNull("originalText");
        } else {
            node.put("originalText", bubble.getOriginalText());
        }
        if (bubble.getTranslatedText() == null) {
            node.putNull("translatedText");
        } else {
            node.put("translatedText", bubble.getTranslatedText());
        }
        node.put("editedByUser", bubble.isEditedByUser());
        node.put("manual", bubble.isManual());
        node.put("visible", bubble.isVisible());
        node.put("state", bubble.getState() != null ? bubble.getState().name() : "DETECTED");
        node.set("style", styleToJson(bubble.getStyle()));
        return node;
    }

    /**
     * Carga un proyecto completo desde disco.
     * @param id identificador del proyecto
     * @return proyecto con sus paginas e imagenes
     * @throws ProjectException si el proyecto no existe o esta corrupto
     */
    public Project load(String id) throws ProjectException {
        // Validamos el identificador antes de resolver rutas
        if (id == null || id.trim().isEmpty()) {
            throw new ProjectException("identificador de proyecto vacio");
        }
        Path projectDir = resolveProjectDir(id.trim(), false);
        Path projectFile = projectDir.resolve(PROJECT_FILE);
        if (!Files.isRegularFile(projectFile)) {
            throw new ProjectException("el proyecto no existe: " + id);
        }
        try {
            JsonNode root = mapper.readTree(Files.readString(projectFile, StandardCharsets.UTF_8));
            int version = root.has("schemaVersion")
                    ? root.path("schemaVersion").asInt(1)
                    : root.path("version").asInt(1);
            Project project = readProject(root, id, projectDir);
            if (version < FORMAT_VERSION) {
                // Antes de reescribir el proyecto migrado guardamos una copia de seguridad
                Path backup = projectDir.resolve("project.json.v" + version + ".bak");
                if (!Files.isRegularFile(backup)) {
                    Files.copy(projectFile, backup, StandardCopyOption.COPY_ATTRIBUTES);
                }
                project.setSchemaVersion(FORMAT_VERSION);
                List<String> originalFiles = new ArrayList<>();
                List<String> cleanedFiles = new ArrayList<>();
                for (int i = 0; i < project.getPages().size(); i++) {
                    originalFiles.add(String.format("page_%04d_original.png", i + 1));
                    Page page = project.getPages().get(i);
                    cleanedFiles.add(page.getCleanedImage() != null
                            ? String.format("page_%04d_cleaned.png", i + 1) : "");
                }
                ObjectNode migrated = buildProjectJson(project, originalFiles, cleanedFiles);
                writeJsonAtomic(projectDir, projectFile, migrated);
                logger.info("Proyecto migrado de schema v{} a v{} (respaldo: {})", version, FORMAT_VERSION,
                        backup.getFileName());
            }
            logger.info("Proyecto cargado: {} ({} paginas, schema v{})", project.getName(),
                    project.getPages().size(), project.getSchemaVersion());
            return project;
        } catch (ProjectException e) {
            throw e;
        } catch (Exception e) {
            throw new ProjectException("no se pudo cargar el proyecto " + id + ": " + e.getMessage(), e);
        }
    }

    /**
     * Reconstruye un proyecto desde su nodo raiz JSON.
     * @param root nodo raiz
     * @param id identificador solicitado
     * @param projectDir carpeta del proyecto
     * @return proyecto reconstruido
     * @throws ProjectException si los datos son invalidos
     */
    private Project readProject(JsonNode root, String id, Path projectDir) throws ProjectException {
        Project project = new Project();
        project.setSchemaVersion(root.has("schemaVersion")
                ? root.path("schemaVersion").asInt(1) : root.path("version").asInt(1));
        project.setId(root.path("id").asText(id));
        project.setName(root.path("name").asText("Untitled project"));
        project.setSourceFileName(root.path("sourceFileName").asText(""));
        project.setSourcePath(root.path("sourcePath").asText(""));
        project.setSourceLanguage(root.path("sourceLanguage").asText("ja"));
        project.setTargetLanguage(root.path("targetLanguage").asText("es"));
        project.setCreatedAt(root.path("createdAt").asLong(project.getCreatedAt()));
        project.setUpdatedAt(root.path("updatedAt").asLong(project.getUpdatedAt()));
        project.setCurrentPageIndex(root.path("currentPageIndex").asInt(0));

        // Glosario opcional del proyecto
        JsonNode glossaryNode = root.path("glossary");
        if (glossaryNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = glossaryNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                project.putGlossaryEntry(field.getKey(), field.getValue().asText(""));
            }
        }

        Path pagesDir = projectDir.resolve("pages");
        JsonNode pagesNode = root.path("pages");
        if (pagesNode.isArray()) {
            for (JsonNode pageNode : pagesNode) {
                Page page = readPage(pageNode, pagesDir, project.getSourceLanguage(), project.getTargetLanguage());
                if (page != null) {
                    project.getPages().add(page);
                }
            }
        }
        // Ajustamos el indice actual si el proyecto quedo sin paginas validas
        if (project.getCurrentPageIndex() >= project.getPages().size()) {
            project.setCurrentPageIndex(Math.max(0, project.getPages().size() - 1));
        }
        return project;
    }

    /**
     * Lista resumenes de proyectos guardados ordenados por actualizacion descendente.
     * @return lista de ProjectSummary (vacia si no hay proyectos)
     * @throws ProjectException si no se puede leer la carpeta raiz
     */
    public List<ProjectSummary> listSummaries() throws ProjectException {
        // Sin carpeta raiz aun no hay proyectos guardados
        if (!Files.isDirectory(projectsDir)) {
            return new ArrayList<>();
        }
        List<ProjectSummary> summaries = new ArrayList<>();
        try (Stream<Path> entries = Files.list(projectsDir)) {
            for (Path entry : (Iterable<Path>) entries::iterator) {
                if (!Files.isDirectory(entry)) {
                    continue;
                }
                Path projectFile = entry.resolve(PROJECT_FILE);
                if (!Files.isRegularFile(projectFile)) {
                    continue;
                }
                try {
                    summaries.add(readSummary(projectFile, entry.getFileName().toString()));
                } catch (Exception e) {
                    // Un proyecto corrupto no debe impedir ver los demas
                    logger.warn("Proyecto ignorado por datos invalidos en {}: {}", projectFile, e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new ProjectException("no se pudieron listar los proyectos: " + e.getMessage(), e);
        }
        summaries.sort(Comparator.comparingLong(ProjectSummary::getUpdatedAt).reversed());
        return summaries;
    }

    /**
     * Elimina un proyecto guardado y todos sus archivos.
     * @param id identificador del proyecto
     * @throws ProjectException si el proyecto no existe o falla el borrado
     */
    public void delete(String id) throws ProjectException {
        // Resolvemos la carpeta validando el identificador
        Path projectDir = resolveProjectDir(id, false);
        try (Stream<Path> walk = Files.walk(projectDir)) {
            // Borramos primero los archivos mas profundos y al final la carpeta
            List<Path> entries = new ArrayList<>();
            walk.sorted(Comparator.reverseOrder()).forEach(entries::add);
            for (Path entry : entries) {
                Files.deleteIfExists(entry);
            }
            logger.info("Proyecto eliminado: {} ({})", id, projectDir);
        } catch (IOException e) {
            throw new ProjectException("no se pudo eliminar el proyecto " + id + ": " + e.getMessage(), e);
        }
    }

    /**
     * Crea una copia segura del proyecto para guardarla en segundo plano.
     * Las imagenes se comparten por referencia porque no se modifican tras asignarse.
     * @param source proyecto original
     * @return copia con paginas, documentos y globos independientes, o null si source es null
     */
    public static Project snapshot(Project source) {
        // Protegemos contra proyectos nulos
        if (source == null) {
            return null;
        }
        Project copy = new Project();
        copy.setId(source.getId());
        copy.setSchemaVersion(source.getSchemaVersion());
        copy.setName(source.getName());
        copy.setSourceFileName(source.getSourceFileName());
        copy.setSourcePath(source.getSourcePath());
        copy.setSourceLanguage(source.getSourceLanguage());
        copy.setTargetLanguage(source.getTargetLanguage());
        copy.setGlossary(source.getGlossary());
        copy.setCreatedAt(source.getCreatedAt());
        copy.setUpdatedAt(source.getUpdatedAt());
        copy.setCurrentPageIndex(source.getCurrentPageIndex());
        for (Page page : source.getPages()) {
            if (page == null) {
                continue;
            }
            Page pageCopy = new Page(page.getIndex(), page.getOriginalImage());
            pageCopy.setCleanedImage(page.getCleanedImage());
            pageCopy.setState(page.getState());
            // Copia profunda del documento editable (capas, bloques y mascaras)
            pageCopy.setDocument(page.getDocument().copy());
            List<Bubble> bubblesCopy = new ArrayList<>();
            for (Bubble bubble : page.getBubbles()) {
                if (bubble != null) {
                    bubblesCopy.add(bubble.copy());
                }
            }
            pageCopy.setBubbles(bubblesCopy);
            copy.getPages().add(pageCopy);
        }
        return copy;
    }

    /**
     * Lee una pagina concreta desde el JSON y sus imagenes PNG.
     * @param pageNode nodo JSON de la pagina
     * @param pagesDir carpeta de imagenes del proyecto
     * @param sourceLanguage idioma origen del proyecto
     * @param targetLanguage idioma destino del proyecto
     * @return pagina reconstruida o null si el nodo no es valido
     * @throws ProjectException si faltan archivos o estan corruptos
     */
    private Page readPage(JsonNode pageNode, Path pagesDir, String sourceLanguage, String targetLanguage)
            throws ProjectException {
        // Leemos indice y nombres de archivo
        int index = pageNode.path("index").asInt(0);
        String originalFile = pageNode.path("originalFile").asText("");
        String cleanedFile = pageNode.path("cleanedFile").asText("");
        Path originalPath = null;
        BufferedImage original = null;
        if (!originalFile.isEmpty()) {
            originalPath = pagesDir.resolve(originalFile).normalize();
            if (!originalPath.startsWith(pagesDir.normalize())) {
                throw new ProjectException("ruta de imagen invalida en el proyecto");
            }
            original = readImage(originalPath);
        }
        boolean originalMissing = original == null;
        if (originalMissing) {
            // Recuperacion: creamos una pagina blanca para no perder el proyecto entero
            logger.warn("Imagen original ausente o ilegible en pagina {}: {}", index,
                    originalPath == null ? "(sin archivo)" : originalPath.getFileName());
            original = createPlaceholderImage();
        }
        BufferedImage cleaned = null;
        if (!cleanedFile.isEmpty()) {
            Path cleanedPath = pagesDir.resolve(cleanedFile).normalize();
            if (!cleanedPath.startsWith(pagesDir.normalize())) {
                throw new ProjectException("ruta de imagen limpia invalida en el proyecto");
            }
            if (Files.isRegularFile(cleanedPath)) {
                cleaned = readImage(cleanedPath);
                if (cleaned == null) {
                    logger.warn("No se pudo leer la imagen limpia {}; se usara la original",
                            cleanedPath.getFileName());
                }
            }
        }

        Page page = new Page(index, original);
        page.setCleanedImage(cleaned);

        JsonNode documentNode = pageNode.path("document");
        if (documentNode.isObject()) {
            // Formato v2: reconstruimos primero el documento completo
            PageDocument document = readDocument(documentNode, pageNode, sourceLanguage, targetLanguage);
            BubbleDocumentAdapter.applyDocumentToPage(page, document);
        } else {
            // Formato v1: reconstruimos globos legados y generamos el documento equivalente
            List<Bubble> bubbles = readLegacyBubbles(pageNode);
            page.setBubbles(bubbles);
            page.getDocument().setPageId("page-" + (index + 1));
            if (originalPath != null) {
                Path relative = pagesDir.getParent() != null
                        ? pagesDir.getParent().relativize(originalPath) : originalPath.getFileName();
                page.getDocument().setOriginalImageReference(relative.toString().replace('\\', '/'));
            }
            page.syncDocumentToBubbles();
        }
        if (originalMissing) {
            // Dejamos constancia de la recuperacion en los metadatos sin sobrescribir el original
            ProcessingMetadata metadata = page.getMetadata();
            String note = metadata.getNote();
            metadata.setNote((note == null || note.isEmpty() ? "" : note + "; ")
                    + "Original image missing; using placeholder");
        }
        // Aplicamos idiomas del proyecto a los bloques sincronizados
        for (TextBlock block : page.getDocument().getTextBlocks()) {
            if (sourceLanguage != null && !sourceLanguage.isEmpty()) {
                block.setSourceLanguage(sourceLanguage);
            }
            if (targetLanguage != null && !targetLanguage.isEmpty()) {
                block.setTargetLanguage(targetLanguage);
            }
        }
        String stateName = pageNode.path("state").asText(PageState.PENDING.name());
        try {
            page.setState(PageState.valueOf(stateName));
        } catch (IllegalArgumentException e) {
            // Un estado desconocido se degrada a PENDING sin romper la carga
            logger.warn("Estado de pagina desconocido '{}'; se usa PENDING", stateName);
            page.setState(PageState.PENDING);
        }
        return page;
    }

    /**
     * Lee un documento editable desde JSON con campos opcionales seguros.
     * @param documentNode nodo "document"
     * @param pageNode nodo de pagina (respaldo de globos legados)
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @return documento reconstruido
     */
    private PageDocument readDocument(JsonNode documentNode, JsonNode pageNode,
                                      String sourceLanguage, String targetLanguage) {
        PageDocument document = new PageDocument();
        document.setId(documentNode.path("id").asText(document.getId()));
        document.setSchemaVersion(documentNode.path("schemaVersion").asInt(PageDocument.SCHEMA_VERSION));
        document.setPageId(documentNode.path("pageId").asText(""));
        document.setOriginalImageReference(documentNode.path("originalImageReference").asText(""));
        document.setCreatedAt(documentNode.path("createdAt").asLong(document.getCreatedAt()));
        document.setUpdatedAt(documentNode.path("updatedAt").asLong(document.getUpdatedAt()));

        JsonNode layersNode = documentNode.path("layers");
        if (layersNode.isArray() && layersNode.size() > 0) {
            List<Layer> layers = new ArrayList<>();
            for (JsonNode layerNode : layersNode) {
                Layer.Type type = Layer.Type.ORIGINAL;
                try {
                    type = Layer.Type.valueOf(layerNode.path("type").asText("ORIGINAL"));
                } catch (IllegalArgumentException e) {
                    logger.warn("Tipo de capa desconocido '{}'; se usa ORIGINAL", layerNode.path("type").asText());
                }
                layers.add(new Layer(layerNode.path("id").asText(null),
                        layerNode.path("name").asText("Layer"), type,
                        layerNode.path("order").asInt(0),
                        layerNode.path("visible").asBoolean(true),
                        layerNode.path("locked").asBoolean(false)));
            }
            document.setLayers(layers);
        }

        JsonNode blocksNode = documentNode.path("textBlocks");
        if (blocksNode.isArray()) {
            for (JsonNode blockNode : blocksNode) {
                document.getTextBlocks().add(readTextBlock(blockNode, sourceLanguage, targetLanguage));
            }
        }
        // Si un proyecto v2 temprano no tiene bloques pero si globos, migramos desde globos
        if (document.getTextBlocks().isEmpty()) {
            List<Bubble> legacy = readLegacyBubbles(pageNode);
            for (Bubble bubble : legacy) {
                document.getTextBlocks().add(BubbleDocumentAdapter.toTextBlock(
                        bubble, sourceLanguage, targetLanguage));
            }
        }

        JsonNode regionsNode = documentNode.path("regions");
        if (regionsNode.isArray()) {
            for (JsonNode regionNode : regionsNode) {
                if (regionNode.isObject()) {
                    document.getRegions().add(readRegion(regionNode));
                }
            }
        }
        if (document.getRegions().isEmpty()) {
            for (TextBlock block : document.getTextBlocks()) {
                document.getRegions().add(block.getRegion().copy());
            }
        }

        JsonNode masksNode = documentNode.path("cleaningMasks");
        if (masksNode.isArray()) {
            for (JsonNode maskNode : masksNode) {
                if (!maskNode.isObject()) {
                    continue;
                }
                CleaningMask mask = new CleaningMask(maskNode.path("id").asText(null),
                        readRegion(maskNode.path("region")),
                        maskNode.path("origin").asText("AUTO"));
                mask.setType(maskNode.path("type").asText("rect"));
                mask.setState(maskNode.path("state").asText("PENDING"));
                mask.setRelatedBlockId(maskNode.path("relatedBlockId").asText(null));
                JsonNode paramsNode = maskNode.path("parameters");
                if (paramsNode.isObject()) {
                    Iterator<Map.Entry<String, JsonNode>> fields = paramsNode.fields();
                    while (fields.hasNext()) {
                        Map.Entry<String, JsonNode> field = fields.next();
                        mask.putParameter(field.getKey(), field.getValue().asText(""));
                    }
                }
                document.getCleaningMasks().add(mask);
            }
        }

        JsonNode metadataNode = documentNode.path("processingMetadata");
        if (metadataNode.isObject()) {
            document.setProcessingMetadata(readMetadata(metadataNode));
        }
        return document;
    }

    /**
     * Lee un bloque de texto editable desde JSON.
     * @param node nodo del bloque
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @return bloque reconstruido
     */
    private TextBlock readTextBlock(JsonNode node, String sourceLanguage, String targetLanguage) {
        TextBlock block = new TextBlock();
        block.setId(node.path("id").asText(null));
        block.setOriginalText(textOrNull(node.path("originalText")));
        block.setTranslatedText(textOrNull(node.path("translatedText")));
        block.setSourceLanguage(node.path("sourceLanguage").asText(sourceLanguage));
        block.setTargetLanguage(node.path("targetLanguage").asText(targetLanguage));
        block.setRegion(readRegion(node.path("region")));
        block.setType(node.path("type").asText("unknown"));
        block.setState(node.path("state").asText("DETECTED"));
        block.setManual(node.path("manual").asBoolean(false));
        block.setEditedByUser(node.path("editedByUser").asBoolean(false));
        block.setSourceRegionId(node.path("sourceRegionId").asText(null));
        block.setStyle(readStyle(node.path("style")));
        block.setVisible(node.path("visible").asBoolean(true));
        block.setLocked(node.path("locked").asBoolean(false));
        block.setMetadata(readMetadata(node.path("metadata")));
        return block;
    }

    /**
     * Lee una region desde JSON.
     * @param node nodo de region
     * @return region reconstruida
     */
    private Region readRegion(JsonNode node) {
        Region region = new Region(node.path("id").asText(null),
                node.path("x").asDouble(0),
                node.path("y").asDouble(0),
                node.path("width").asDouble(1),
                node.path("height").asDouble(1));
        JsonNode polygonNode = node.path("polygon");
        if (polygonNode.isArray()) {
            List<double[]> points = new ArrayList<>();
            for (JsonNode pair : polygonNode) {
                if (pair.isArray() && pair.size() >= 2) {
                    points.add(new double[]{pair.get(0).asDouble(), pair.get(1).asDouble()});
                }
            }
            region.setPolygon(points);
        }
        return region;
    }

    /**
     * Lee un estilo tipografico desde JSON.
     * @param node nodo de estilo
     * @return estilo reconstruido
     */
    private TextStyle readStyle(JsonNode node) {
        TextStyle style = new TextStyle();
        if (node == null || !node.isObject()) {
            return style;
        }
        style.setFontFamily(node.path("fontFamily").asText("Dialog"));
        style.setFontSize(node.path("fontSize").asInt(0));
        style.setColor(node.path("color").asText("#000000"));
        style.setBold(node.path("bold").asBoolean(true));
        style.setItalic(node.path("italic").asBoolean(false));
        style.setHorizontalAlignment(node.path("horizontalAlignment").asText("center"));
        style.setVerticalAlignment(node.path("verticalAlignment").asText("middle"));
        style.setLineSpacing(node.path("lineSpacing").asDouble(1.0));
        style.setLetterSpacing(node.path("letterSpacing").asDouble(0.0));
        style.setPadding(node.path("padding").asInt(5));
        style.setRotation(node.path("rotation").asDouble(0.0));
        return style;
    }

    /**
     * Lee metadatos de procesamiento desde JSON.
     * @param node nodo de metadatos
     * @return metadatos reconstruidos
     */
    private ProcessingMetadata readMetadata(JsonNode node) {
        ProcessingMetadata metadata = new ProcessingMetadata();
        if (node != null && node.isObject()) {
            metadata.setProvider(node.path("provider").asText(""));
            metadata.setTimestamp(node.path("timestamp").asLong(0));
            metadata.setState(node.path("state").asText(""));
            metadata.setNote(node.path("note").asText(""));
        }
        return metadata;
    }

    /**
     * Lee los globos legados de una pagina.
     * @param pageNode nodo de pagina
     * @return lista de globos
     */
    private List<Bubble> readLegacyBubbles(JsonNode pageNode) {
        List<Bubble> bubbles = new ArrayList<>();
        JsonNode bubblesNode = pageNode.path("bubbles");
        if (bubblesNode.isArray()) {
            for (JsonNode bubbleNode : bubblesNode) {
                Bubble bubble = new Bubble();
                bubble.setId(textOrNull(bubbleNode.path("id")));
                bubble.setX(bubbleNode.path("x").asInt(0));
                bubble.setY(bubbleNode.path("y").asInt(0));
                bubble.setWidth(bubbleNode.path("width").asInt(0));
                bubble.setHeight(bubbleNode.path("height").asInt(0));
                bubble.setOriginalText(textOrNull(bubbleNode.path("originalText")));
                bubble.setTranslatedText(textOrNull(bubbleNode.path("translatedText")));
                bubble.setEditedByUser(bubbleNode.path("editedByUser").asBoolean(false));
                bubble.setManual(bubbleNode.path("manual").asBoolean(false));
                bubble.setVisible(bubbleNode.path("visible").asBoolean(true));
                if (bubbleNode.has("state")) {
                    try {
                        bubble.setState(com.mangatl.models.BlockState.valueOf(
                                bubbleNode.path("state").asText("DETECTED")));
                    } catch (IllegalArgumentException e) {
                        logger.warn("Estado de bloque desconocido '{}'; se usa DETECTED",
                                bubbleNode.path("state").asText());
                        bubble.setState(com.mangatl.models.BlockState.DETECTED);
                    }
                }
                if (bubbleNode.has("style")) {
                    bubble.setStyle(readStyle(bubbleNode.path("style")));
                }
                bubbles.add(bubble);
            }
        }
        return bubbles;
    }

    /**
     * Crea una imagen blanca de respaldo cuando falta el original de una pagina.
     * @return imagen placeholder RGB
     */
    private static BufferedImage createPlaceholderImage() {
        BufferedImage placeholder = new BufferedImage(800, 1200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = placeholder.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, placeholder.getWidth(), placeholder.getHeight());
        } finally {
            g.dispose();
        }
        return placeholder;
    }

    /**
     * Escribe un nodo JSON de forma atomica usando un temporal en la misma carpeta.
     * @param dir carpeta destino
     * @param target archivo destino
     * @param root nodo JSON
     * @throws IOException si falla la escritura
     */
    private void writeJsonAtomic(Path dir, Path target, ObjectNode root) throws IOException {
        Path temp = Files.createTempFile(dir, "project", ".tmp");
        try {
            Files.writeString(temp, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root),
                    StandardCharsets.UTF_8);
            moveReplacing(temp, target);
        } finally {
            // Limpiamos el temporal si algo fallo antes de moverlo
            try {
                Files.deleteIfExists(temp);
            } catch (IOException cleanupError) {
                logger.debug("No se pudo limpiar el temporal {}: {}", temp, cleanupError.getMessage());
            }
        }
    }

    /**
     * Lee un resumen ligero desde project.json sin cargar imagenes.
     * @param projectFile archivo project.json
     * @param folderName nombre de la carpeta (respaldo de id)
     * @return resumen del proyecto
     * @throws Exception si el JSON no se puede leer
     */
    private ProjectSummary readSummary(Path projectFile, String folderName) throws Exception {
        // Parseamos solo los metadatos y contamos paginas traducidas
        JsonNode root = mapper.readTree(Files.readString(projectFile, StandardCharsets.UTF_8));
        String id = root.path("id").asText(folderName);
        JsonNode pagesNode = root.path("pages");
        int pageCount = 0;
        int translatedPages = 0;
        if (pagesNode.isArray()) {
            for (JsonNode pageNode : pagesNode) {
                pageCount++;
                boolean translated = false;
                for (JsonNode bubbleNode : pageNode.path("bubbles")) {
                    JsonNode translatedNode = bubbleNode.path("translatedText");
                    if (!translatedNode.isMissingNode() && !translatedNode.isNull()
                            && !translatedNode.asText("").trim().isEmpty()) {
                        translated = true;
                        break;
                    }
                }
                if (!translated) {
                    for (JsonNode blockNode : pageNode.path("document").path("textBlocks")) {
                        JsonNode translatedNode = blockNode.path("translatedText");
                        if (!translatedNode.isMissingNode() && !translatedNode.isNull()
                                && !translatedNode.asText("").trim().isEmpty()) {
                            translated = true;
                            break;
                        }
                    }
                }
                if (translated) {
                    translatedPages++;
                }
            }
        }
        return new ProjectSummary(
                id,
                root.path("name").asText("Untitled project"),
                root.path("sourceFileName").asText(""),
                pageCount,
                translatedPages,
                root.path("sourceLanguage").asText("ja"),
                root.path("targetLanguage").asText("es"),
                root.path("updatedAt").asLong(projectFile.toFile().lastModified())
        );
    }

    /**
     * Resuelve la carpeta de un proyecto validando que no salga de projectsDir.
     * @param id identificador del proyecto
     * @param create true si debe crear la carpeta
     * @return ruta de la carpeta del proyecto
     * @throws ProjectException si el id no es seguro
     */
    private Path resolveProjectDir(String id, boolean create) throws ProjectException {
        // El id solo admite letras, digitos, guiones y guion bajo
        if (id == null || !id.matches("[A-Za-z0-9_-]+")) {
            throw new ProjectException("identificador de proyecto invalido: " + id);
        }
        Path dir = projectsDir.resolve(id).normalize();
        if (!dir.startsWith(projectsDir)) {
            throw new ProjectException("ruta de proyecto fuera de la carpeta permitida");
        }
        if (create) {
            try {
                Files.createDirectories(dir);
            } catch (IOException e) {
                throw new ProjectException("no se pudo crear la carpeta del proyecto: " + e.getMessage(), e);
            }
        } else if (!Files.isDirectory(dir)) {
            throw new ProjectException("el proyecto no existe: " + id);
        }
        return dir;
    }

    /**
     * Escribe una imagen PNG en un archivo temporal y la mueve al destino.
     * @param target archivo destino
     * @param image imagen a escribir
     * @throws IOException si la imagen es nula o falla la escritura
     */
    private void writePngAtomic(Path target, BufferedImage image) throws IOException {
        // Validamos la imagen antes de crear archivos
        if (image == null) {
            throw new IOException("imagen nula para " + target.getFileName());
        }
        Path temp = Files.createTempFile(target.getParent(), "page", ".tmp");
        try {
            if (!ImageIO.write(image, "png", temp.toFile())) {
                throw new IOException("no hay codificador PNG disponible");
            }
            moveReplacing(temp, target);
        } finally {
            // Limpiamos el temporal si la escritura fallo
            try {
                Files.deleteIfExists(temp);
            } catch (IOException cleanupError) {
                logger.debug("No se pudo limpiar el temporal {}: {}", temp, cleanupError.getMessage());
            }
        }
    }

    /**
     * Mueve un archivo reemplazando el destino de forma atomica si es posible.
     * @param temp archivo origen
     * @param target archivo destino
     * @throws IOException si falla el movimiento
     */
    private void moveReplacing(Path temp, Path target) throws IOException {
        // Preferimos movimiento atomico dentro de la misma carpeta
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            // Algunos sistemas de archivos no soportan movimiento atomico
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Lee una imagen PNG y devuelve null si no existe o no es legible.
     * @param path ruta de la imagen
     * @return imagen o null
     */
    private BufferedImage readImage(Path path) {
        // ImageIO devuelve null cuando el archivo no es una imagen valida
        try {
            return ImageIO.read(path.toFile());
        } catch (IOException e) {
            logger.warn("No se pudo leer la imagen {}: {}", path, e.getMessage());
            return null;
        }
    }

    /**
     * Convierte un nodo JSON en texto o null cuando es nulo/ausente.
     * @param node nodo a leer
     * @return texto o null
     */
    private static String textOrNull(JsonNode node) {
        // Un campo nulo se conserva como null en el modelo
        return node == null || node.isMissingNode() || node.isNull() ? null : node.asText();
    }
}
