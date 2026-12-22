package com.mangatl.controllers;

import com.mangatl.config.AppConfig;
import com.mangatl.exceptions.InpaintingException;
import com.mangatl.exceptions.OcrException;
import com.mangatl.exceptions.TranslationException;
import com.mangatl.models.Bubble;
import com.mangatl.models.Page;
import com.mangatl.models.PageState;
import com.mangatl.providers.ocr.OcrProvider;
import com.mangatl.providers.translation.TranslationProvider;
import com.mangatl.services.FlaskClient;
import com.mangatl.services.InpaintingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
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
        logger.info("Pipeline completado sobre la pagina: {} globos", translated.size());
        return page;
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
        merged.add(manualBubble);
        Page result = new Page(page.getIndex(), original, cleaned, merged);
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
