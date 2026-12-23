package com.mangatl.controllers;

import com.mangatl.config.AppConfig;
import com.mangatl.exceptions.InpaintingException;
import com.mangatl.exceptions.OcrException;
import com.mangatl.exceptions.TranslationException;
import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.CleaningMask;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.models.WorkflowStage;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.InpaintingService;
import com.mangatl.workflow.ContextualTranslationService;
import com.mangatl.workflow.ReprocessResult;
import com.mangatl.workflow.TranslationContext;
import com.mangatl.workflow.TranslationRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * TranslationController coordina el flujo de traduccion de una pagina.
 * Orquesta el pipeline: OcrProvider -> InpaintingService -> TranslationProvider,
 * seleccionando el provider de OCR segun el idioma origen y propagando los
 * errores al llamador mediante TranslationException.
 */
public class TranslationController {

    // Logger para registrar eventos y errores de procesamiento
    private static final Logger logger = LoggerFactory.getLogger(TranslationController.class);
    // Provider de OCR para japones
    private volatile OcrProvider japaneseOcrProvider;
    // Provider de OCR para coreano
    private volatile OcrProvider koreanOcrProvider;
    // Provider de traduccion activo
    private volatile TranslationProvider translationProvider;
    // Cliente Flask para operaciones auxiliares con el microservidor
    private final FlaskClient flaskClient;
    // Servicio que borra el texto original de las paginas
    private volatile InpaintingService inpaintingService;

    /**
     * Constructor de compatibilidad con un unico OcrProvider (se usa para japones).
     * Crea un InpaintingService a partir de la configuracion global.
     * @param ocrProvider proveedor de OCR
     * @param translationProvider proveedor de traduccion
     * @param flaskClient cliente HTTP para el microservidor Flask
     */
    public TranslationController(OcrProvider ocrProvider, TranslationProvider translationProvider, FlaskClient flaskClient) {
        this(ocrProvider, ocrProvider, translationProvider, flaskClient, new InpaintingService(flaskClient));
    }

    /**
     * Constructor completo del pipeline de traduccion.
     * @param japaneseOcrProvider proveedor de OCR japones
     * @param koreanOcrProvider proveedor de OCR coreano
     * @param translationProvider proveedor de traduccion
     * @param flaskClient cliente HTTP para el microservidor Flask
     * @param inpaintingService servicio de inpainting
     */
    public TranslationController(OcrProvider japaneseOcrProvider, OcrProvider koreanOcrProvider,
                                 TranslationProvider translationProvider, FlaskClient flaskClient,
                                 InpaintingService inpaintingService) {
        // Guardamos las dependencias inyectadas
        this.japaneseOcrProvider = japaneseOcrProvider;
        this.koreanOcrProvider = koreanOcrProvider;
        this.translationProvider = translationProvider;
        this.flaskClient = flaskClient;
        this.inpaintingService = inpaintingService;
    }

    /**
     * Selecciona el OcrProvider adecuado segun el idioma origen.
     * @param sourceLanguage codigo de idioma origen ("ja" o "ko")
     * @return provider de OCR correspondiente
     * @throws TranslationException si el idioma no esta soportado o falta el provider
     */
    private OcrProvider selectOcrProvider(String sourceLanguage) throws TranslationException {
        // Normalizamos el codigo para comparar sin importar mayusculas
        String language = sourceLanguage == null ? "" : sourceLanguage.trim().toLowerCase();
        if ("ja".equals(language)) {
            if (japaneseOcrProvider == null) {
                throw new TranslationException("no hay proveedor de OCR japones configurado");
            }
            return japaneseOcrProvider;
        }
        if ("ko".equals(language)) {
            if (koreanOcrProvider == null) {
                throw new TranslationException("no hay proveedor de OCR coreano configurado");
            }
            return koreanOcrProvider;
        }
        // Cualquier otro idioma no esta soportado por la aplicacion
        throw new TranslationException("idioma origen no soportado: " + sourceLanguage);
    }

    /**
     * Ejecuta OCR y traduccion sobre una imagen codificada en Base64 (sin inpainting).
     * @param imageBase64 imagen codificada en Base64
     * @param sourceLanguage idioma origen "ja" o "ko"
     * @param targetLanguage idioma destino "es" o "en"
     * @return lista de Bubble con las traducciones aplicadas
     * @throws TranslationException si el OCR o la traduccion fallan
     */
    public List<Bubble> processPage(String imageBase64, String sourceLanguage, String targetLanguage) throws TranslationException {
        // Seleccionamos el provider segun el idioma origen
        OcrProvider provider = selectOcrProvider(sourceLanguage);
        List<Bubble> bubbles;
        try {
            // Detectamos los globos con el provider elegido
            bubbles = provider.detectBubbles(imageBase64);
        } catch (OcrException e) {
            // Registramos y propagamos el fallo de OCR
            logger.error("Error de OCR ({}): {}", sourceLanguage, e.getMessage(), e);
            throw new TranslationException("fallo el OCR (" + sourceLanguage + "): " + e.getMessage(), e);
        }
        // Si no hay globos devolvemos una lista vacia (resultado valido)
        if (bubbles == null || bubbles.isEmpty()) {
            logger.warn("No se detectaron globos en la imagen proporcionada");
            return new ArrayList<>();
        }
        // Traducimos cada globo detectado
        return translateBubbles(bubbles, sourceLanguage, targetLanguage);
    }

    /**
     * Traduce una lista de globos rellenando su campo translatedText.
     * @param bubbles globos con originalText ya relleno
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @return la misma lista de globos con las traducciones aplicadas
     * @throws TranslationException si el proveedor de traduccion falla
     */
    public List<Bubble> translateBubbles(List<Bubble> bubbles, String sourceLanguage, String targetLanguage) throws TranslationException {
        // Validamos que exista un proveedor de traduccion
        if (translationProvider == null) {
            throw new TranslationException("no hay proveedor de traduccion configurado");
        }
        // Normalizamos los codigos de idioma antes de pasarlos al proveedor
        String normalizedSource = normalizeLanguage(sourceLanguage);
        String normalizedTarget = normalizeLanguage(targetLanguage);
        List<Bubble> result = new ArrayList<>();
        if (bubbles == null) {
            return result;
        }
        for (Bubble bubble : bubbles) {
            // Obtenemos el texto original detectado por OCR
            String original = bubble.getOriginalText();
            if (original == null || original.trim().isEmpty()) {
                // Sin texto no hay nada que traducir; conservamos el globo
                bubble.setTranslatedText("");
                result.add(bubble);
                continue;
            }
            // Traducimos el texto original al idioma destino
            String translated = translationProvider.translate(original, normalizedSource, normalizedTarget);
            // Guardamos la traduccion en el modelo
            bubble.setTranslatedText(translated);
            result.add(bubble);
        }
        // Registramos exito indicando cuantos globos se procesaron
        logger.info("Traduccion completada: {} globos procesados ({} -> {})", result.size(), normalizedSource, normalizedTarget);
        return result;
    }

    /**
     * Normaliza un codigo de idioma a minusculas y sin espacios.
     * @param language codigo de idioma recibido
     * @return codigo normalizado o cadena vacia si es nulo
     */
    private static String normalizeLanguage(String language) {
        // Evitamos diferencias entre "JA", "ja" o " ja "
        return language == null ? "" : language.trim().toLowerCase();
    }

    /**
     * Ejecuta el pipeline completo sobre una pagina en memoria:
     * OCR -> InpaintingService -> TranslationProvider.
     * @param image imagen original de la pagina
     * @param sourceLanguage idioma origen "ja" o "ko"
     * @param targetLanguage idioma destino "es" o "en"
     * @return Page procesada con imagen limpia y globos traducidos
     * @throws TranslationException si cualquier etapa del pipeline falla
     */
    public Page processImage(BufferedImage image, String sourceLanguage, String targetLanguage) throws TranslationException {
        // Validamos la imagen de entrada
        if (image == null) {
            throw new TranslationException("no se puede procesar una imagen nula");
        }
        // Codificamos la imagen como PNG base64 para el OCR
        String imageBase64;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", out)) {
                throw new TranslationException("no se pudo codificar la imagen como PNG para el OCR");
            }
            imageBase64 = Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (TranslationException e) {
            throw e;
        } catch (Exception e) {
            throw new TranslationException("no se pudo preparar la imagen para el OCR: " + e.getMessage(), e);
        }

        // Etapa 1: OCR
        OcrProvider provider = selectOcrProvider(sourceLanguage);
        List<Bubble> bubbles;
        try {
            bubbles = provider.detectBubbles(imageBase64);
        } catch (OcrException e) {
            logger.error("Error de OCR ({}): {}", sourceLanguage, e.getMessage(), e);
            throw new TranslationException("fallo el OCR (" + sourceLanguage + "): " + e.getMessage(), e);
        }
        if (bubbles == null) {
            bubbles = new ArrayList<>();
        }

        // Etapa 2: Inpainting (borrar el texto original antes de traducir)
        BufferedImage cleaned = image;
        if (!bubbles.isEmpty()) {
            if (inpaintingService == null) {
                throw new TranslationException("no hay servicio de inpainting configurado");
            }
            try {
                cleaned = inpaintingService.eraseText(image, bubbles);
            } catch (InpaintingException e) {
                logger.error("Error de inpainting: {}", e.getMessage(), e);
                throw new TranslationException("fallo el inpainting: " + e.getMessage(), e);
            }
        }

        // Etapa 3: Traduccion de cada globo
        List<Bubble> translated = translateBubbles(bubbles, sourceLanguage, targetLanguage);

        // Construimos la pagina procesada
        Page page = new Page(0, image, cleaned, translated);
        page.setState(PageState.APPROVED);
        for (Bubble bubble : translated) {
            if (bubble.getTranslatedText() != null && !bubble.getTranslatedText().trim().isEmpty()) {
                bubble.setState(BlockState.TRANSLATED);
            }
        }
        page.getMetadata().setProvider(translationProvider != null
                ? translationProvider.getClass().getSimpleName() : "");
        page.getMetadata().setTimestamp(System.currentTimeMillis());
        page.getMetadata().setState(WorkflowStage.TRANSLATED.name());
        page.getMetadata().setNote("Globos procesados: " + translated.size());
        page.syncDocumentToBubbles(sourceLanguage, targetLanguage);
        logger.info("Pipeline completado sobre la pagina: {} globos", translated.size());
        return page;
    }

    /**
     * Reprocesa una pagina existente conservando traducciones editadas,
     * bloques manuales, posiciones, estilos y mascaras. Solo traduce los
     * bloques nuevos que el OCR detecte.
     * @param page pagina existente
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @return nueva pagina reprocesada (la original no se modifica si falla)
     * @throws TranslationException si OCR, inpainting o traduccion fallan
     */
    public Page reprocessPage(Page page, String sourceLanguage, String targetLanguage)
            throws TranslationException {
        return reprocessPageDetailed(page, sourceLanguage, targetLanguage,
                Collections.emptyMap(), "").getPage();
    }

    /**
     * Reprocesa una pagina con contexto y glosario opcionales, devolviendo
     * tambien bloques conservados y conflictos detectados.
     * @param page pagina existente
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param glossary glosario del proyecto (puede ser null)
     * @param pageContext contexto limitado (puede ser vacio)
     * @return resultado con pagina y conflictos
     * @throws TranslationException si alguna etapa falla
     */
    public ReprocessResult reprocessPageDetailed(Page page, String sourceLanguage, String targetLanguage,
                                                 Map<String, String> glossary, String pageContext)
            throws TranslationException {
        if (page == null || page.getOriginalImage() == null) {
            throw new TranslationException("no hay una pagina valida para reprocesar");
        }
        BufferedImage original = page.getOriginalImage();
        // Etapa 1: OCR sobre la imagen original
        OcrProvider provider = selectOcrProvider(sourceLanguage);
        List<Bubble> detected;
        try {
            detected = provider.detectBubbles(encodePngBase64(original));
        } catch (OcrException e) {
            logger.error("Error de OCR al reprocesar ({}): {}", sourceLanguage, e.getMessage(), e);
            throw new TranslationException("fallo el OCR (" + sourceLanguage + "): " + e.getMessage(), e);
        }
        if (detected == null) {
            detected = new ArrayList<>();
        }
        // Trabajamos sobre copias para no modificar la pagina original si algo falla
        List<Bubble> merged = new ArrayList<>();
        for (Bubble existing : page.getBubbles()) {
            if (existing != null) {
                merged.add(existing.copy());
            }
        }
        List<String> conflicts = new ArrayList<>();
        int preserved = 0;
        for (Bubble existing : merged) {
            if (isProtectedBubble(existing)) {
                preserved++;
            }
        }
        Map<String, Bubble> pending = new LinkedHashMap<>();
        List<String> originalTexts = new ArrayList<>();
        for (Bubble detectedBubble : detected) {
            if (detectedBubble == null) {
                continue;
            }
            Bubble match = findMatchingBubble(merged, detectedBubble);
            if (match != null) {
                if (isProtectedBubble(match)) {
                    String oldText = match.getOriginalText() == null ? "" : match.getOriginalText().trim();
                    String newText = detectedBubble.getOriginalText() == null ? ""
                            : detectedBubble.getOriginalText().trim();
                    if (!oldText.isEmpty() && !newText.isEmpty() && !oldText.equals(newText)) {
                        conflicts.add("Bloque " + match.getId() + ": OCR detecto '" + newText
                                + "' pero se conserva '" + oldText + "'");
                    }
                    continue;
                }
                // Bloque existente sin traducir: conservamos identidad y posicion
                if (detectedBubble.getOriginalText() != null
                        && !detectedBubble.getOriginalText().trim().isEmpty()) {
                    match.setOriginalText(detectedBubble.getOriginalText());
                }
                match.setManual(false);
                match.setState(BlockState.TRANSLATION_PENDING);
                if (match.getTranslatedText() == null || match.getTranslatedText().trim().isEmpty()) {
                    ensureStableId(match);
                    pending.put(match.getId(), match);
                }
                continue;
            }
            Bubble fresh = detectedBubble.copy();
            ensureStableId(fresh);
            // Evitamos colisiones de ID con bloques existentes
            while (containsId(merged, fresh.getId())) {
                fresh.setId("auto-" + UUID.randomUUID());
            }
            fresh.setState(BlockState.TRANSLATION_PENDING);
            merged.add(fresh);
            if (fresh.getOriginalText() != null && !fresh.getOriginalText().trim().isEmpty()) {
                pending.put(fresh.getId(), fresh);
            }
        }
        // Etapa 2: traducir solo bloques nuevos/pendientes de forma atomica
        List<TranslationRequest> requests = new ArrayList<>();
        for (Bubble bubble : pending.values()) {
            requests.add(new TranslationRequest(bubble.getId(), bubble.getOriginalText()));
        }
        int newlyTranslated = 0;
        if (!requests.isEmpty()) {
            if (translationProvider == null) {
                throw new TranslationException("no hay proveedor de traduccion configurado");
            }
            TranslationContext context = new TranslationContext(normalizeLanguage(sourceLanguage),
                    normalizeLanguage(targetLanguage), pageContext, glossary);
            // Un fallo de proveedor lanza TranslationException y no aplica cambios
            Map<String, String> translations = ContextualTranslationService.translate(
                    requests, context, translationProvider);
            for (Bubble bubble : pending.values()) {
                String translated = translations.get(bubble.getId());
                if (translated == null) {
                    throw new TranslationException("faltan traducciones para el bloque " + bubble.getId());
                }
                bubble.setTranslatedText(translated);
                bubble.setState(translated.trim().isEmpty()
                        ? BlockState.TRANSLATION_PENDING : BlockState.TRANSLATED);
                newlyTranslated++;
            }
        }
        // Etapa 3: regenerar imagen limpia respetando mascaras existentes
        BufferedImage cleaned = generateCleanedImage(original, merged, activeMasks(page));
        // Construimos la nueva pagina conservando capas, regiones y mascaras
        Page result = new Page(page.getIndex(), original, cleaned, merged);
        result.setDocument(page.getDocument().copy());
        result.setState(page.getState() != null ? page.getState() : PageState.APPROVED);
        result.getMetadata().setProvider(translationProvider != null
                ? translationProvider.getClass().getSimpleName() : "");
        result.getMetadata().setTimestamp(System.currentTimeMillis());
        result.getMetadata().setState(WorkflowStage.TRANSLATED.name());
        result.getMetadata().setNote("Reprocesado: " + preserved + " conservados, "
                + newlyTranslated + " traducidos, " + conflicts.size() + " conflictos");
        result.syncDocumentToBubbles(sourceLanguage, targetLanguage);
        logger.info("Reproceso completado: {} conservados, {} traducidos, {} conflictos",
                preserved, newlyTranslated, conflicts.size());
        return new ReprocessResult(result, preserved, newlyTranslated, conflicts);
    }

    /**
     * Traduce un solo bloque explicitamente sin alterar los demas.
     * Si el proveedor falla la traduccion previa se conserva intacta.
     * @param bubble bloque a retraducir
     * @param sourceLanguage idioma origen
     * @param targetLanguage idioma destino
     * @param glossary glosario opcional
     * @param pageContext contexto limitado opcional
     * @return traduccion aplicada
     * @throws TranslationException si el proveedor falla
     */
    public String translateBlock(Bubble bubble, String sourceLanguage, String targetLanguage,
                                 Map<String, String> glossary, String pageContext)
            throws TranslationException {
        if (bubble == null) {
            throw new TranslationException("no hay bloque para traducir");
        }
        String original = bubble.getOriginalText();
        if (original == null || original.trim().isEmpty()) {
            bubble.setTranslatedText("");
            bubble.setState(BlockState.TRANSLATION_PENDING);
            return "";
        }
        String id = bubble.getId() != null && !bubble.getId().trim().isEmpty()
                ? bubble.getId() : "block-" + UUID.randomUUID();
        TranslationContext context = new TranslationContext(normalizeLanguage(sourceLanguage),
                normalizeLanguage(targetLanguage), pageContext, glossary);
        Map<String, String> translations = ContextualTranslationService.translate(
                List.of(new TranslationRequest(id, original)), context, translationProvider);
        String translated = translations.get(id);
        if (translated == null) {
            throw new TranslationException("el proveedor no devolvio traduccion para el bloque " + id);
        }
        bubble.setTranslatedText(translated);
        bubble.setState(translated.trim().isEmpty()
                ? BlockState.TRANSLATION_PENDING : BlockState.TRANSLATED);
        return translated;
    }

    /**
     * Regenera la limpieza no destructiva aplicando globos y mascaras manuales
     * sobre la imagen original. Si falla, conserva la limpieza anterior.
     * @param page pagina a limpiar
     * @throws TranslationException si no hay servicio o falla el inpainting
     */
    public void applyManualCleaning(Page page) throws TranslationException {
        if (page == null || page.getOriginalImage() == null) {
            throw new TranslationException("no hay una pagina valida para limpiar");
        }
        List<CleaningMask> masks = activeMasks(page);
        List<Bubble> bubbles = page.getBubbles();
        if ((bubbles == null || bubbles.isEmpty()) && masks.isEmpty()) {
            page.setCleanedImage(null);
            page.getMetadata().setState(WorkflowStage.CLEANING_PENDING.name());
            return;
        }
        BufferedImage cleaned = generateCleanedImage(page.getOriginalImage(), bubbles, masks);
        // Solo tras exito actualizamos la imagen y los estados de las mascaras
        page.setCleanedImage(cleaned);
        for (CleaningMask mask : masks) {
            mask.setState("APPLIED");
        }
        page.getMetadata().setTimestamp(System.currentTimeMillis());
        page.getMetadata().setNote("Limpieza regenerada con " + masks.size() + " mascara(s) manual(es)");
    }

    /**
     * Restaura la vista original de la pagina ocultando la imagen limpia
     * sin borrar el original ni las mascaras guardadas.
     * @param page pagina a restaurar
     */
    public void restoreOriginal(Page page) {
        if (page == null) {
            return;
        }
        page.setCleanedImage(null);
        page.getMetadata().setNote("Vista original restaurada");
        page.getMetadata().setTimestamp(System.currentTimeMillis());
    }

    /**
     * Indica si un globo existente esta protegido frente a reprocesos.
     * @param bubble globo a evaluar
     * @return true si tiene traduccion, fue editado o es manual
     */
    public static boolean isProtectedBubble(Bubble bubble) {
        if (bubble == null) {
            return false;
        }
        if (bubble.isManual() || bubble.isEditedByUser()) {
            return true;
        }
        return bubble.getTranslatedText() != null && !bubble.getTranslatedText().trim().isEmpty();
    }

    /**
     * Busca un globo existente que corresponda a una deteccion OCR.
     * @param existing globos existentes
     * @param detected globo detectado
     * @return globo coincidente o null
     */
    private static Bubble findMatchingBubble(List<Bubble> existing, Bubble detected) {
        String detectedId = detected.getId();
        if (detectedId != null && !detectedId.trim().isEmpty()) {
            for (Bubble bubble : existing) {
                if (detectedId.equals(bubble.getId())) {
                    return bubble;
                }
            }
        }
        // Coincidencia geometrica por centro contenido o solape significativo
        for (Bubble bubble : existing) {
            if (bubble.getWidth() <= 0 || bubble.getHeight() <= 0
                    || detected.getWidth() <= 0 || detected.getHeight() <= 0) {
                continue;
            }
            double cx = detected.getX() + detected.getWidth() / 2.0;
            double cy = detected.getY() + detected.getHeight() / 2.0;
            if (cx >= bubble.getX() && cx <= bubble.getX() + bubble.getWidth()
                    && cy >= bubble.getY() && cy <= bubble.getY() + bubble.getHeight()) {
                return bubble;
            }
            double ix0 = Math.max(bubble.getX(), detected.getX());
            double iy0 = Math.max(bubble.getY(), detected.getY());
            double ix1 = Math.min(bubble.getX() + bubble.getWidth(), detected.getX() + detected.getWidth());
            double iy1 = Math.min(bubble.getY() + bubble.getHeight(), detected.getY() + detected.getHeight());
            double intersection = Math.max(0, ix1 - ix0) * Math.max(0, iy1 - iy0);
            double minArea = Math.min((double) bubble.getWidth() * bubble.getHeight(),
                    (double) detected.getWidth() * detected.getHeight());
            if (minArea > 0 && intersection / minArea >= 0.5) {
                return bubble;
            }
        }
        return null;
    }

    /**
     * Garantiza un ID estable no vacio en un globo.
     * @param bubble globo a normalizar
     */
    private static void ensureStableId(Bubble bubble) {
        if (bubble.getId() == null || bubble.getId().trim().isEmpty()) {
            bubble.setId("auto-" + UUID.randomUUID());
        }
    }

    /**
     * Comprueba si un ID ya existe en la lista de globos.
     * @param bubbles lista de globos
     * @param id id buscado
     * @return true si existe
     */
    private static boolean containsId(List<Bubble> bubbles, String id) {
        for (Bubble bubble : bubbles) {
            if (id != null && id.equals(bubble.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Devuelve las mascaras activas (no ignoradas) de una pagina.
     * @param page pagina a inspeccionar
     * @return lista de mascaras activas
     */
    private static List<CleaningMask> activeMasks(Page page) {
        List<CleaningMask> active = new ArrayList<>();
        if (page == null) {
            return active;
        }
        for (CleaningMask mask : page.getCleaningMasks()) {
            if (mask != null && !"IGNORED".equalsIgnoreCase(mask.getState())) {
                active.add(mask);
            }
        }
        return active;
    }

    /**
     * Genera la imagen limpia a partir de original, globos y mascaras activas.
     * @param original imagen original
     * @param bubbles globos a limpiar
     * @param masks mascaras manuales/activas
     * @return imagen limpia o la original si no hay regiones
     * @throws TranslationException si falta el servicio o falla el inpainting
     */
    private BufferedImage generateCleanedImage(BufferedImage original, List<Bubble> bubbles,
                                               List<CleaningMask> masks) throws TranslationException {
        // Separamos mascaras aditivas (pintar/borrar texto) de las de borrador
        List<CleaningMask> additive = new ArrayList<>();
        List<CleaningMask> eraser = new ArrayList<>();
        if (masks != null) {
            for (CleaningMask mask : masks) {
                if (isEraseMask(mask)) {
                    eraser.add(mask);
                } else {
                    additive.add(mask);
                }
            }
        }
        boolean noBubbles = bubbles == null || bubbles.isEmpty();
        boolean noAdditive = additive.isEmpty();
        if (noBubbles && noAdditive) {
            if (eraser.isEmpty()) {
                return original;
            }
            // Solo hay borrador: la base limpia es la original con las zonas restauradas
            return restoreErasedRegions(original, original, eraser);
        }
        if (inpaintingService == null) {
            throw new TranslationException("no hay servicio de inpainting configurado");
        }
        BufferedImage cleaned;
        try {
            if (noAdditive) {
                cleaned = inpaintingService.eraseText(original, bubbles);
            } else {
                cleaned = inpaintingService.eraseWithMasks(original,
                        noBubbles ? Collections.emptyList() : bubbles, additive);
            }
        } catch (InpaintingException e) {
            logger.error("Error de inpainting: {}", e.getMessage(), e);
            throw new TranslationException("fallo el inpainting: " + e.getMessage(), e);
        }
        if (eraser.isEmpty()) {
            return cleaned;
        }
        return restoreErasedRegions(original, cleaned, eraser);
    }

    /**
     * Indica si una mascara representa un trazo de borrador no destructivo.
     * @param mask mascara a evaluar
     * @return true si restaura pixeles originales
     */
    private static boolean isEraseMask(CleaningMask mask) {
        if (mask == null) {
            return false;
        }
        if (mask.getType() != null && "erase".equalsIgnoreCase(mask.getType().trim())) {
            return true;
        }
        String flag = mask.getParameters().get("erase");
        return flag != null && ("true".equalsIgnoreCase(flag.trim()) || "1".equals(flag.trim()));
    }

    /**
     * Restaura los pixeles originales en las zonas cubiertas por mascaras de
     * borrador sobre una copia de la imagen limpia.
     * @param original imagen original inmutable
     * @param cleaned imagen limpia de partida
     * @param erasers mascaras de borrador
     * @return copia de la imagen limpia con las zonas restauradas
     */
    private static BufferedImage restoreErasedRegions(BufferedImage original, BufferedImage cleaned,
                                                      List<CleaningMask> erasers) {
        BufferedImage output = new BufferedImage(cleaned.getWidth(), cleaned.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = output.createGraphics();
        try {
            g.drawImage(cleaned, 0, 0, null);
            for (CleaningMask mask : erasers) {
                if (mask == null || mask.getRegion() == null) {
                    continue;
                }
                com.mangatl.models.Region region = mask.getRegion();
                java.awt.Shape shape;
                if (!region.getPolygon().isEmpty()) {
                    java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();
                    boolean first = true;
                    for (double[] point : region.getPolygon()) {
                        if (point == null || point.length < 2) {
                            continue;
                        }
                        if (first) {
                            path.moveTo(point[0], point[1]);
                            first = false;
                        } else {
                            path.lineTo(point[0], point[1]);
                        }
                    }
                    if (first) {
                        continue;
                    }
                    double radius = parseRadius(mask);
                    if (radius > 0 && region.getPolygon().size() == 1) {
                        double[] point = region.getPolygon().get(0);
                        shape = new java.awt.geom.Ellipse2D.Double(point[0] - radius,
                                point[1] - radius, radius * 2.0, radius * 2.0);
                    } else if (radius > 0) {
                        shape = new java.awt.BasicStroke((float) (radius * 2.0),
                                java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
                                .createStrokedShape(path);
                    } else {
                        path.closePath();
                        shape = path;
                    }
                } else {
                    shape = new java.awt.geom.Rectangle2D.Double(region.getX(), region.getY(),
                            region.getWidth(), region.getHeight());
                }
                java.awt.Shape previousClip = g.getClip();
                g.setClip(shape);
                g.drawImage(original, 0, 0, null);
                g.setClip(previousClip);
            }
        } finally {
            g.dispose();
        }
        return output;
    }

    /**
     * Lee el radio de pincel guardado en los parametros de una mascara.
     * @param mask mascara
     * @return radio positivo o 0 si no aplica
     */
    private static double parseRadius(CleaningMask mask) {
        String value = mask.getParameters().get("radius");
        if (value == null || value.trim().isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Double.parseDouble(value));
        } catch (NumberFormatException e) {
            logger.warn("Radio de pincel invalido '{}' en mascara {}", value, mask.getId());
            return 0;
        }
    }

    /**
     * Procesa manualmente una region seleccionada por el usuario como ultimo recurso.
     * Solo ejecuta OCR, inpainting y traduccion sobre la nueva region: los globos
     * existentes (traducidos o editados) se conservan intactos y nunca se retraducen.
     * @param page pagina actual con sus globos e imagen limpia previa (puede no tener)
     * @param x coordenada X de la seleccion en pixeles de la imagen original
     * @param y coordenada Y de la seleccion en pixeles de la imagen original
     * @param width ancho de la seleccion en pixeles
     * @param height alto de la seleccion en pixeles
     * @param sourceLanguage idioma origen "ja" o "ko"
     * @param targetLanguage idioma destino "es" o "en"
     * @return nueva Page con la region limpia y el globo manual agregado
     * @throws TranslationException si el OCR, el inpainting o la traduccion fallan
     */
    public Page processManualRegion(Page page, int x, int y, int width, int height,
                                    String sourceLanguage, String targetLanguage)
            throws TranslationException {
        // Validamos la pagina y su imagen original antes de recortar
        if (page == null || page.getOriginalImage() == null) {
            throw new TranslationException("no hay una pagina valida para la seleccion manual");
        }
        BufferedImage original = page.getOriginalImage();
        // Recortamos la seleccion a los limites reales de la imagen
        int x0 = Math.max(0, Math.min(original.getWidth(), x));
        int y0 = Math.max(0, Math.min(original.getHeight(), y));
        int x1 = Math.max(0, Math.min(original.getWidth(), x + width));
        int y1 = Math.max(0, Math.min(original.getHeight(), y + height));
        int regionWidth = x1 - x0;
        int regionHeight = y1 - y0;
        if (regionWidth < 4 || regionHeight < 4) {
            throw new TranslationException("la seleccion es demasiado pequena para leer texto");
        }

        // Recortamos solo la zona elegida para pasarla al OCR
        BufferedImage crop = new BufferedImage(regionWidth, regionHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = crop.createGraphics();
        try {
            graphics.drawImage(original, 0, 0, regionWidth, regionHeight,
                    x0, y0, x0 + regionWidth, y0 + regionHeight, null);
        } finally {
            graphics.dispose();
        }

        // Etapa 1: OCR unicamente sobre el recorte seleccionado
        OcrProvider provider = selectOcrProvider(sourceLanguage);
        List<Bubble> detected;
        try {
            detected = provider.detectBubbles(encodePngBase64(crop));
        } catch (OcrException e) {
            logger.error("Error de OCR en seleccion manual ({}): {}", sourceLanguage, e.getMessage(), e);
            throw new TranslationException("fallo el OCR de la seleccion (" + sourceLanguage + "): "
                    + e.getMessage(), e);
        }

        // Unimos los textos detectados dentro de la seleccion en un solo globo manual
        StringBuilder combinedText = new StringBuilder();
        if (detected != null) {
            for (Bubble part : detected) {
                if (part == null || part.getOriginalText() == null) {
                    continue;
                }
                String text = part.getOriginalText().trim();
                if (text.isEmpty()) {
                    continue;
                }
                if (combinedText.length() > 0) {
                    combinedText.append(' ');
                }
                combinedText.append(text);
            }
        }
        String originalText = combinedText.toString().trim();
        Bubble manualBubble = new Bubble("manual-" + UUID.randomUUID(), x0, y0,
                regionWidth, regionHeight, originalText, null, false, true);

        // Etapa 2: inpainting incremental sobre la imagen ya limpia (o la original si aun no hay)
        BufferedImage base = page.getCleanedImage() != null ? page.getCleanedImage() : original;
        BufferedImage cleaned = base;
        if (!originalText.isEmpty() && inpaintingService != null) {
            try {
                cleaned = inpaintingService.eraseText(base, List.of(manualBubble));
            } catch (InpaintingException e) {
                logger.error("Error de inpainting en seleccion manual: {}", e.getMessage(), e);
                throw new TranslationException("fallo el inpainting de la seleccion: " + e.getMessage(), e);
            }
        }

        // Etapa 3: traducir solo el texto nuevo detectado en la seleccion
        if (!originalText.isEmpty()) {
            if (translationProvider == null) {
                throw new TranslationException("no hay proveedor de traduccion configurado");
            }
            String translated = translationProvider.translate(originalText,
                    normalizeLanguage(sourceLanguage), normalizeLanguage(targetLanguage));
            manualBubble.setTranslatedText(translated);
        } else {
            // Sin texto legible el globo manual queda listo para edicion en el panel lateral
            manualBubble.setTranslatedText("");
        }

        // Conservamos intactos los globos existentes y agregamos el nuevo globo manual
        List<Bubble> merged = new ArrayList<>(page.getBubbles());
        manualBubble.setState(manualBubble.getTranslatedText() != null
                && !manualBubble.getTranslatedText().trim().isEmpty()
                ? BlockState.TRANSLATED : BlockState.MANUAL_EDITED);
        merged.add(manualBubble);
        Page result = new Page(page.getIndex(), original, cleaned, merged);
        // Conservamos capas, regiones y mascaras existentes de la pagina
        result.setDocument(page.getDocument().copy());
        result.getMetadata().setTimestamp(System.currentTimeMillis());
        result.getMetadata().setNote("Region manual agregada");
        result.syncDocumentToBubbles(sourceLanguage, targetLanguage);
        result.setState(PageState.EDITED);
        logger.info("Region manual procesada en ({}, {}, {}, {}) con {} globo(s) previos conservados",
                x0, y0, regionWidth, regionHeight, page.getBubbles().size());
        return result;
    }

    /**
     * Codifica una imagen como PNG en Base64 para enviarla al OCR.
     * @param image imagen a codificar
     * @return cadena Base64 del PNG
     * @throws TranslationException si la imagen no se puede codificar
     */
    private static String encodePngBase64(BufferedImage image) throws TranslationException {
        // Reutilizamos el mismo contrato PNG base64 que usa processImage
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", out)) {
                throw new TranslationException("no se pudo codificar la imagen como PNG para el OCR");
            }
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (TranslationException e) {
            throw e;
        } catch (Exception e) {
            throw new TranslationException("no se pudo preparar la seleccion para el OCR: "
                    + e.getMessage(), e);
        }
    }

    /**
     * Reemplaza los proveedores activos sin recrear el controlador.
     * Se usa cuando el usuario guarda cambios de configuracion en Ajustes.
     * @param newJapaneseOcrProvider nuevo proveedor de OCR japones
     * @param newKoreanOcrProvider nuevo proveedor de OCR coreano
     * @param newTranslationProvider nuevo proveedor de traduccion
     * @param newInpaintingService nuevo servicio de inpainting
     */
    public synchronized void updateProviders(OcrProvider newJapaneseOcrProvider,
                                             OcrProvider newKoreanOcrProvider,
                                             TranslationProvider newTranslationProvider,
                                             InpaintingService newInpaintingService) {
        // Asignamos los nuevos proveedores de forma atomica para el hilo de UI
        this.japaneseOcrProvider = newJapaneseOcrProvider;
        this.koreanOcrProvider = newKoreanOcrProvider;
        this.translationProvider = newTranslationProvider;
        this.inpaintingService = newInpaintingService;
        logger.info("Proveedores de traduccion recargados desde la configuracion");
    }

    /**
     * Devuelve el proveedor de traduccion activo.
     * @return proveedor actual
     */
    public TranslationProvider getTranslationProvider() {
        // Expuesto para diagnosticos y pruebas
        return translationProvider;
    }

    /**
     * Devuelve el cliente Flask configurado en el controlador.
     * @return FlaskClient inyectado
     */
    public FlaskClient getFlaskClient() {
        // Util para diagnosticos y pantallas que necesiten el cliente
        return flaskClient;
    }
}
