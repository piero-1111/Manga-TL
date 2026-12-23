package com.mangatl.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mangatl.config.AppConfig;
import com.mangatl.exceptions.InpaintingException;
import com.mangatl.models.Bubble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;

/**
 * InpaintingService borra el texto original de los globos detectados.
 * Intenta primero el microservidor Flask (OpenCV) y, si no esta disponible
 * y el respaldo local esta habilitado, pinta los globos de blanco con Java2D.
 */
public class InpaintingService {

    // Logger para registrar el modo de inpainting usado y los fallos
    private static final Logger logger = LoggerFactory.getLogger(InpaintingService.class);
    // Cliente Flask para el inpainting remoto (puede ser null en pruebas locales)
    private final FlaskClient flaskClient;
    // Indica si se debe intentar primero el inpainting remoto
    private final boolean flaskEnabled;
    // Indica si se permite el respaldo local con Java2D
    private final boolean localFallbackEnabled;
    // Mapper JSON para leer la respuesta de Flask
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Crea el servicio con la configuracion global de la aplicacion.
     * @param flaskClient cliente Flask para el inpainting remoto
     */
    public InpaintingService(FlaskClient flaskClient) {
        // Leemos las banderas de configuracion
        this(flaskClient, AppConfig.get().isFlaskInpaintingEnabled(), AppConfig.get().isLocalInpaintingFallbackEnabled());
    }

    /**
     * Crea el servicio a partir de una configuracion explicita.
     * @param flaskClient cliente Flask para el inpainting remoto
     * @param config configuracion con las banderas de inpainting
     */
    public InpaintingService(FlaskClient flaskClient, AppConfig config) {
        // Delegamos en el constructor con banderas explicitas
        this(flaskClient, config.isFlaskInpaintingEnabled(), config.isLocalInpaintingFallbackEnabled());
    }

    /**
     * Crea el servicio con dependencias y banderas explicitas.
     * @param flaskClient cliente Flask (puede ser null)
     * @param flaskEnabled intentar primero el inpainting remoto
     * @param localFallbackEnabled permitir el respaldo local Java2D
     */
    public InpaintingService(FlaskClient flaskClient, boolean flaskEnabled, boolean localFallbackEnabled) {
        // Guardamos la configuracion recibida
        this.flaskClient = flaskClient;
        this.flaskEnabled = flaskEnabled;
        this.localFallbackEnabled = localFallbackEnabled;
    }

    /**
     * Borra el texto de los globos indicados sobre la imagen proporcionada.
     * @param image imagen original de la pagina
     * @param bubbles globos cuyas regiones deben limpiarse
     * @return imagen limpia (nueva instancia o la misma si no hay globos)
     * @throws InpaintingException si no hay ningun metodo disponible o todo falla
     */
    public BufferedImage eraseText(BufferedImage image, List<Bubble> bubbles) throws InpaintingException {
        // Validamos la imagen de entrada
        if (image == null) {
            throw new InpaintingException("no se puede aplicar inpainting a una imagen nula");
        }
        // Si no hay globos no hay nada que borrar
        if (bubbles == null || bubbles.isEmpty()) {
            return image;
        }

        // 1) Intentamos el microservidor Flask (OpenCV) si esta habilitado
        if (flaskEnabled && flaskClient != null) {
            try {
                BufferedImage remote = eraseWithFlask(image, bubbles);
                if (remote != null) {
                    logger.info("Inpainting aplicado por el microservidor Flask ({} globos)", bubbles.size());
                    return remote;
                }
            } catch (Exception e) {
                // Registramos el fallo y evaluamos el respaldo local
                logger.warn("Fallo el inpainting remoto en Flask: {}", e.getMessage());
            }
        }

        // 2) Respaldo local con Java2D
        if (localFallbackEnabled) {
            logger.info("Aplicando inpainting local Java2D ({} globos)", bubbles.size());
            return eraseLocally(image, bubbles);
        }

        // Sin alternativas disponibles, propagamos el error
        throw new InpaintingException("ningun metodo de inpainting pudo procesar la pagina");
    }

    /**
     * Borra globos y mascaras manuales opcionales (rectangulo, poligono, pincel).
     * Usa Flask primero si esta habilitado y cae al respaldo local Java2D.
     * @param image imagen original de la pagina
     * @param bubbles globos detectados o manuales a limpiar
     * @param masks mascaras adicionales de limpieza
     * @return imagen limpia (misma instancia si no hay regiones)
     * @throws InpaintingException si no hay metodo disponible o todo falla
     */
    public BufferedImage eraseWithMasks(BufferedImage image, List<Bubble> bubbles,
                                        List<com.mangatl.models.CleaningMask> masks) throws InpaintingException {
        if (image == null) {
            throw new InpaintingException("no se puede aplicar inpainting a una imagen nula");
        }
        boolean noBubbles = bubbles == null || bubbles.isEmpty();
        boolean noMasks = masks == null || masks.isEmpty();
        if (noBubbles && noMasks) {
            return image;
        }
        if (flaskEnabled && flaskClient != null) {
            try {
                String encoded;
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    if (!ImageIO.write(image, "png", out)) {
                        throw new InpaintingException("no se pudo codificar la imagen como PNG");
                    }
                    encoded = Base64.getEncoder().encodeToString(out.toByteArray());
                } catch (java.io.IOException e) {
                    throw new InpaintingException("no se pudo codificar la imagen como PNG: " + e.getMessage(), e);
                }
                String response = flaskClient.performInpaintWithMasks(encoded,
                        noBubbles ? java.util.Collections.emptyList() : bubbles,
                        noMasks ? java.util.Collections.emptyList() : masks);
                if (response != null) {
                    JsonNode root = mapper.readTree(response);
                    String cleanedBase64 = root.path("image").asText("");
                    if (!cleanedBase64.isEmpty()) {
                        byte[] bytes = Base64.getDecoder().decode(cleanedBase64);
                        BufferedImage cleaned = ImageIO.read(new ByteArrayInputStream(bytes));
                        if (cleaned != null) {
                            logger.info("Inpainting con mascaras aplicado por Flask");
                            return cleaned;
                        }
                    }
                }
                logger.warn("El microservidor Flask no devolvio inpainting con mascaras: {}",
                        flaskClient.getLastError());
            } catch (Exception e) {
                logger.warn("Fallo el inpainting remoto con mascaras en Flask: {}", e.getMessage());
            }
        }
        if (localFallbackEnabled) {
            logger.info("Aplicando inpainting local Java2D con mascaras");
            return eraseMasksLocally(image,
                    noBubbles ? java.util.Collections.emptyList() : bubbles,
                    noMasks ? java.util.Collections.emptyList() : masks);
        }
        throw new InpaintingException("ningun metodo de inpainting pudo procesar la pagina");
    }

    /**
     * Borra solo mascaras de limpieza sobre la imagen indicada.
     * @param image imagen original o base
     * @param masks mascaras a aplicar
     * @return imagen limpia o la misma si no hay mascaras
     * @throws InpaintingException si falla el inpainting
     */
    public BufferedImage eraseMasks(BufferedImage image, List<com.mangatl.models.CleaningMask> masks)
            throws InpaintingException {
        return eraseWithMasks(image, java.util.Collections.emptyList(), masks);
    }

    /**
     * Intenta aplicar inpainting a traves del microservidor Flask.
     * @param image imagen original
     * @param bubbles globos a borrar
     * @return imagen limpia o null si Flask no respondio correctamente
     */
    private BufferedImage eraseWithFlask(BufferedImage image, List<Bubble> bubbles) throws Exception {
        // Codificamos la imagen como PNG base64 (formato que el respaldo puro siempre soporta)
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", out)) {
            throw new InpaintingException("no se pudo codificar la imagen como PNG");
        }
        String encoded = Base64.getEncoder().encodeToString(out.toByteArray());
        // Enviamos la peticion de inpainting con los globos
        String response = flaskClient.performInpaint(encoded, bubbles);
        if (response == null) {
            String detail = flaskClient.getLastError();
            logger.warn("El microservidor Flask no devolvio respuesta de inpainting: {}", detail);
            return null;
        }
        // Extraemos el campo "image" de la respuesta JSON
        JsonNode root = mapper.readTree(response);
        String cleanedBase64 = root.path("image").asText("");
        if (cleanedBase64.isEmpty()) {
            logger.warn("La respuesta de inpainting no contiene el campo 'image'");
            return null;
        }
        // Decodificamos la imagen resultante
        byte[] bytes = Base64.getDecoder().decode(cleanedBase64);
        BufferedImage cleaned = ImageIO.read(new ByteArrayInputStream(bytes));
        if (cleaned == null) {
            logger.warn("No se pudo decodificar la imagen devuelta por el inpainting");
            return null;
        }
        return cleaned;
    }

    /**
     * Respaldo local: copia la imagen y pinta de blanco los globos detectados.
     * @param image imagen original
     * @param bubbles globos cuyas regiones se cubren de blanco
     * @return nueva imagen RGB limpia
     */
    BufferedImage eraseLocally(BufferedImage image, List<Bubble> bubbles) {
        return eraseMasksLocally(image, bubbles, java.util.Collections.emptyList());
    }

    /**
     * Respaldo local con globos y mascaras (rect, poligono, pincel).
     * Respeta el filtro de seguridad del 60% del area de pagina.
     * @param image imagen original
     * @param bubbles globos a cubrir de blanco
     * @param masks mascaras adicionales
     * @return nueva imagen RGB limpia sin modificar la original
     */
    BufferedImage eraseMasksLocally(BufferedImage image, List<Bubble> bubbles,
                                    List<com.mangatl.models.CleaningMask> masks) {
        // Creamos una copia RGB del mismo tamano para no modificar la original
        BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        double pageArea = (double) copy.getWidth() * copy.getHeight();
        Graphics2D g = copy.createGraphics();
        try {
            // Dibujamos la imagen original como base
            g.drawImage(image, 0, 0, null);
            // Activamos suavizado para los bordes redondeados
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            if (bubbles != null) {
                for (Bubble bubble : bubbles) {
                    if (bubble == null) {
                        continue;
                    }
                    // Margen proporcional al tamano del globo para cubrir el texto completo
                    int padding = Math.max(2, Math.min(bubble.getWidth(), bubble.getHeight()) / 12);
                    int x = bubble.getX() - padding;
                    int y = bubble.getY() - padding;
                    int w = bubble.getWidth() + padding * 2;
                    int h = bubble.getHeight() + padding * 2;
                    // Ignoramos cajas que cubririan casi toda la pagina
                    if (pageArea > 0 && w > 0 && h > 0 && w * (double) h > pageArea * 0.60) {
                        logger.warn("Rectangulo de inpainting local ignorado por ser demasiado grande");
                        continue;
                    }
                    int x0 = Math.max(0, x);
                    int y0 = Math.max(0, y);
                    int x1 = Math.min(copy.getWidth(), x + w);
                    int y1 = Math.min(copy.getHeight(), y + h);
                    if (x1 <= x0 || y1 <= y0) {
                        continue;
                    }
                    g.fillRoundRect(x0, y0, x1 - x0, y1 - y0, 10, 10);
                }
            }
            if (masks != null) {
                for (com.mangatl.models.CleaningMask mask : masks) {
                    if (mask == null || mask.getRegion() == null
                            || "IGNORED".equalsIgnoreCase(mask.getState())) {
                        continue;
                    }
                    com.mangatl.models.Region region = mask.getRegion();
                    String type = mask.getType() == null ? "rect" : mask.getType().trim().toLowerCase();
                    if (("polygon".equals(type) || "brush".equals(type)) && !region.getPolygon().isEmpty()) {
                        java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();
                        boolean first = true;
                        double minX = Double.MAX_VALUE;
                        double minY = Double.MAX_VALUE;
                        double maxX = -Double.MAX_VALUE;
                        double maxY = -Double.MAX_VALUE;
                        for (double[] point : region.getPolygon()) {
                            if (first) {
                                path.moveTo(point[0], point[1]);
                                first = false;
                            } else {
                                path.lineTo(point[0], point[1]);
                            }
                            minX = Math.min(minX, point[0]);
                            minY = Math.min(minY, point[1]);
                            maxX = Math.max(maxX, point[0]);
                            maxY = Math.max(maxY, point[1]);
                        }
                        if ("polygon".equals(type)) {
                            path.closePath();
                        }
                        double radius = 0.0;
                        if ("brush".equals(type)) {
                            radius = 6.0;
                            String radiusText = mask.getParameters().get("radius");
                            if (radiusText != null) {
                                try {
                                    radius = Math.max(1.0, Double.parseDouble(radiusText));
                                } catch (NumberFormatException e) {
                                    logger.warn("Radio de pincel invalido '{}'; se usa 6", radiusText);
                                    radius = 6.0;
                                }
                            }
                        }
                        // El area cubierta por un pincel incluye su radio alrededor del trazo
                        double coveredWidth = (maxX - minX) + radius * 2.0;
                        double coveredHeight = (maxY - minY) + radius * 2.0;
                        if (pageArea > 0 && coveredWidth * coveredHeight > pageArea * 0.60) {
                            logger.warn("Mascara de inpainting local ignorada por ser demasiado grande");
                            continue;
                        }
                        if ("polygon".equals(type)) {
                            g.fill(path);
                        } else {
                            g.setStroke(new java.awt.BasicStroke((float) (radius * 2.0),
                                    java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                            g.draw(path);
                            g.setStroke(new java.awt.BasicStroke());
                        }
                    } else {
                        int x = (int) Math.round(region.getX());
                        int y = (int) Math.round(region.getY());
                        int w = (int) Math.round(region.getWidth());
                        int h = (int) Math.round(region.getHeight());
                        if (pageArea > 0 && w > 0 && h > 0 && w * (double) h > pageArea * 0.60) {
                            logger.warn("Mascara rectangular local ignorada por ser demasiado grande");
                            continue;
                        }
                        int x0 = Math.max(0, x);
                        int y0 = Math.max(0, y);
                        int x1 = Math.min(copy.getWidth(), x + w);
                        int y1 = Math.min(copy.getHeight(), y + h);
                        if (x1 > x0 && y1 > y0) {
                            g.fillRoundRect(x0, y0, x1 - x0, y1 - y0, 10, 10);
                        }
                    }
                }
            }
        } finally {
            // Liberamos los recursos graficos siempre
            g.dispose();
        }
        return copy;
    }
}
