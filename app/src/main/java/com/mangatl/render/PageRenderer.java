package com.mangatl.render;

import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.BubbleDocumentAdapter;
import com.mangatl.models.Layer;
import com.mangatl.models.PageDocument;
import com.mangatl.models.TextBlock;
import com.mangatl.models.TextStyle;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PageRenderer compone la imagen final de una pagina a partir del documento
 * editable: respeta capas, estilos tipograficos, alineacion, rotacion,
 * interlineado y ajuste automatico. No depende de JavaFX ni de capturas de
 * pantalla, por lo que la vista previa y la exportacion comparten resultado.
 */
public final class PageRenderer {

    // Limites del ajuste automatico de fuente
    public static final int MAX_AUTO_FONT_SIZE = 20;
    public static final int MIN_FONT_SIZE = 7;
    // Familias disponibles en el sistema para validar fallback de fuentes
    private static final Set<String> AVAILABLE_FAMILIES = loadAvailableFamilies();

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private PageRenderer() {
        // No se instancia
    }

    /**
     * Renderiza una pagina usando su imagen original, imagen limpia y documento.
     * Si la capa de limpieza esta oculta se usa la original; si la capa de texto
     * esta oculta no se dibuja ningun bloque.
     * @param page pagina con imagenes y documento
     * @return imagen final o null si no hay imagen
     */
    public static BufferedImage renderPage(com.mangatl.models.Page page) {
        // Protegemos paginas nulas
        if (page == null) {
            return null;
        }
        PageDocument document = page.getDocument();
        List<Bubble> bubbles = page.getBubbles();
        List<TextBlock> blocks = new ArrayList<>();
        if (bubbles != null) {
            for (Bubble bubble : bubbles) {
                if (bubble != null) {
                    blocks.add(BubbleDocumentAdapter.toTextBlock(bubble, "ja", "es"));
                }
            }
        }
        return renderInternal(page.getOriginalImage(), page.getCleanedImage(), blocks,
                document != null ? document : new PageDocument());
    }

    /**
     * Renderiza un documento editable sobre las imagenes de la pagina.
     * @param original imagen original sin modificar
     * @param cleaned imagen limpia o null si aun no existe
     * @param document documento con capas y bloques
     * @return imagen final o null si no hay imagen base
     */
    public static BufferedImage render(BufferedImage original, BufferedImage cleaned, PageDocument document) {
        PageDocument safeDocument = document != null ? document : new PageDocument();
        return renderInternal(original, cleaned, safeDocument.getTextBlocks(), safeDocument);
    }

    /**
     * Renderiza una lista legada de globos sobre una imagen base con la capa de
     * texto visible, manteniendo compatibilidad con BubbleRenderer.
     * @param base imagen base (limpia u original)
     * @param bubbles globos con traduccion
     * @return imagen compuesta o la misma base si no hay textos que dibujar
     */
    public static BufferedImage renderLegacy(BufferedImage base, List<Bubble> bubbles) {
        if (base == null) {
            return null;
        }
        List<TextBlock> blocks = new ArrayList<>();
        if (bubbles != null) {
            for (Bubble bubble : bubbles) {
                if (bubble != null && bubble.getTranslatedText() != null
                        && !bubble.getTranslatedText().trim().isEmpty()
                        && bubble.getWidth() > 0 && bubble.getHeight() > 0
                        && bubble.isVisible()) {
                    blocks.add(BubbleDocumentAdapter.toTextBlock(bubble, "ja", "es"));
                }
            }
        }
        if (blocks.isEmpty()) {
            return base;
        }
        PageDocument document = new PageDocument();
        document.getTextBlocks().addAll(blocks);
        // En modo legado la base ya fue elegida por el llamador
        return composite(base, blocks, true, true);
    }

    /**
     * Implementacion comun de renderizado con seleccion de capas.
     * @param original imagen original
     * @param cleaned imagen limpia
     * @param blocks bloques a dibujar
     * @param document documento con capas
     * @return imagen final o misma base si no hay textos
     */
    private static BufferedImage renderInternal(BufferedImage original, BufferedImage cleaned,
                                                List<TextBlock> blocks, PageDocument document) {
        // Elegimos la base segun visibilidad de la capa de limpieza
        boolean cleaningVisible = document.isLayerVisible(Layer.Type.CLEANING);
        BufferedImage base = cleaningVisible && cleaned != null ? cleaned : original;
        if (base == null) {
            base = original != null ? original : cleaned;
        }
        if (base == null) {
            return null;
        }
        boolean textLayerVisible = document.isLayerVisible(Layer.Type.TEXT);
        boolean manualLayerVisible = document.isLayerVisible(Layer.Type.MANUAL);
        return composite(base, blocks, textLayerVisible, manualLayerVisible);
    }

    /**
     * Compone la imagen base con los bloques cuyo texto y capa son visibles.
     * @param base imagen base
     * @param blocks bloques candidatos
     * @param textLayerVisible visibilidad de la capa de texto
     * @param manualLayerVisible visibilidad de la capa de elementos manuales
     * @return base tal cual si no hay elementos dibujables; copia compuesta si los hay
     */
    private static BufferedImage composite(BufferedImage base, List<TextBlock> blocks,
                                           boolean textLayerVisible, boolean manualLayerVisible) {
        List<TextBlock> drawable = new ArrayList<>();
        if (blocks != null) {
            for (TextBlock block : blocks) {
                if (block == null || !block.isVisible()) {
                    continue;
                }
                if (!textLayerVisible) {
                    continue;
                }
                if (block.isManual() && !manualLayerVisible) {
                    continue;
                }
                String state = block.getState() == null ? "" : block.getState().trim().toUpperCase();
                if (BlockState.IGNORED.name().equals(state)) {
                    continue;
                }
                String text = block.getTranslatedText();
                if (text == null || text.trim().isEmpty()) {
                    continue;
                }
                if (block.getRegion() == null || block.getRegion().getWidth() <= 0
                        || block.getRegion().getHeight() <= 0) {
                    continue;
                }
                drawable.add(block);
            }
        }
        if (drawable.isEmpty()) {
            return base;
        }
        // Copia RGB para no modificar la imagen base y evitar problemas con JPEG
        BufferedImage output = new BufferedImage(base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = output.createGraphics();
        try {
            g.drawImage(base, 0, 0, null);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            for (TextBlock block : drawable) {
                drawBlock(g, block, output.getWidth(), output.getHeight());
            }
        } finally {
            g.dispose();
        }
        return output;
    }

    /**
     * Dibuja un bloque respetando su estilo tipografico y rotacion.
     * @param g contexto grafico de salida
     * @param block bloque a dibujar
     * @param imageWidth ancho de la imagen final
     * @param imageHeight alto de la imagen final
     */
    private static void drawBlock(Graphics2D g, TextBlock block, int imageWidth, int imageHeight) {
        int x = (int) Math.max(0, Math.round(block.getRegion().getX()));
        int y = (int) Math.max(0, Math.round(block.getRegion().getY()));
        int width = (int) Math.min(imageWidth - x, Math.round(block.getRegion().getWidth()));
        int height = (int) Math.min(imageHeight - y, Math.round(block.getRegion().getHeight()));
        if (width <= 0 || height <= 0) {
            return;
        }
        TextStyle style = block.getStyle() != null ? block.getStyle() : new TextStyle();
        Graphics2D target = (Graphics2D) g.create();
        try {
            // La rotacion se aplica alrededor del centro de la caja para no desplazar el bloque
            if (Math.abs(style.getRotation()) > 0.001) {
                double centerX = x + width / 2.0;
                double centerY = y + height / 2.0;
                AffineTransform rotated = new AffineTransform();
                rotated.translate(centerX, centerY);
                rotated.rotate(Math.toRadians(style.getRotation()));
                rotated.translate(-centerX, -centerY);
                target.setTransform(rotated);
            }
            // Fondo blanco suave para garantizar legibilidad sobre cualquier fondo
            target.setColor(new Color(255, 255, 255, 245));
            target.fillRoundRect(x, y, width, height, 10, 10);
            int padding = Math.max(0, style.getPadding());
            int innerX = x + padding;
            int innerY = y + padding;
            int innerWidth = Math.max(1, width - padding * 2);
            int innerHeight = Math.max(1, height - padding * 2);
            TextLayout layout = layoutText(target, block.getTranslatedText().trim(), innerWidth, innerHeight, style);
            target.setColor(parseColor(style.getColor()));
            target.setFont(layout.font);
            target.setClip(x, y, width, height);
            drawLines(target, layout, innerX, innerY, innerWidth, innerHeight, style);
        } finally {
            target.dispose();
        }
    }

    /**
     * Calcula el ajuste de texto (fuente, lineas y desbordamiento) para un bloque.
     * Se usa tambien para detectar desbordamientos sin renderizar la pagina.
     * @param g contexto grafico con el que medir
     * @param text texto a ajustar
     * @param width ancho disponible
     * @param height alto disponible
     * @param style estilo tipografico
     * @return resultado del ajuste
     */
    public static TextLayout layoutText(Graphics2D g, String text, int width, int height, TextStyle style) {
        TextStyle safeStyle = style != null ? style : new TextStyle();
        int maxWidth = Math.max(1, width);
        int startSize = safeStyle.getFontSize() > 0 ? safeStyle.getFontSize() : MAX_AUTO_FONT_SIZE;
        // Probamos tamanos decrecientes sin partir palabras siempre que sea posible
        for (int size = startSize; size >= MIN_FONT_SIZE; size--) {
            Font font = buildFont(safeStyle, size, text);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            List<String> lines = wrapText(text, fm, maxWidth, false);
            if (lines == null) {
                continue;
            }
            int lineHeight = Math.max(1, (int) Math.round(fm.getHeight() * safeStyle.getLineSpacing()));
            int totalHeight = lines.size() * lineHeight;
            if (totalHeight <= height) {
                return new TextLayout(font, fm, lines, lineHeight, false);
            }
        }
        // Ultimo recurso: fuente minima y particion de palabras si no cabe completo
        Font font = buildFont(safeStyle, MIN_FONT_SIZE, text);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = wrapText(text, fm, maxWidth, true);
        if (lines == null || lines.isEmpty()) {
            lines = new ArrayList<>();
            lines.add(ellipsize(text, fm, maxWidth));
        }
        int lineHeight = Math.max(1, (int) Math.round(fm.getHeight() * safeStyle.getLineSpacing()));
        boolean overflow = lines.size() * lineHeight > height;
        if (overflow) {
            // Recortamos las lineas que entren para no invadir fuera de la caja
            int maxLines = Math.max(1, height / lineHeight);
            if (lines.size() > maxLines) {
                lines = new ArrayList<>(lines.subList(0, maxLines));
            }
        }
        return new TextLayout(font, fm, lines, lineHeight, overflow);
    }

    /**
     * Dibuja las lineas segun alineacion horizontal y vertical.
     * @param g contexto destino
     * @param layout layout calculado
     * @param x area interior x
     * @param y area interior y
     * @param width ancho interior
     * @param height alto interior
     * @param style estilo con alineaciones
     */
    private static void drawLines(Graphics2D g, TextLayout layout, int x, int y,
                                  int width, int height, TextStyle style) {
        int totalHeight = layout.lines.size() * layout.lineHeight;
        int startY;
        String vertical = style.getVerticalAlignment();
        if ("top".equals(vertical)) {
            startY = y + layout.fm.getAscent();
        } else if ("bottom".equals(vertical)) {
            startY = y + Math.max(0, height - totalHeight) + layout.fm.getAscent();
        } else {
            startY = y + Math.max(0, (height - totalHeight) / 2) + layout.fm.getAscent();
        }
        String horizontal = style.getHorizontalAlignment();
        for (int i = 0; i < layout.lines.size(); i++) {
            String line = layout.lines.get(i);
            int lineWidth = layout.fm.stringWidth(line);
            int lineX;
            if ("left".equals(horizontal)) {
                lineX = x;
            } else if ("right".equals(horizontal)) {
                lineX = x + Math.max(0, width - lineWidth);
            } else {
                lineX = x + Math.max(0, (width - lineWidth) / 2);
            }
            g.drawString(line, lineX, startY + i * layout.lineHeight);
        }
    }

    /**
     * Construye una fuente Java2D con familia fallback, negrita/cursiva y espaciado.
     * @param style estilo tipografico
     * @param size tamano en puntos
     * @param text texto que debe poder representarse si es posible
     * @return fuente lista para dibujar
     */
    public static Font buildFont(TextStyle style, int size, String text) {
        String family = resolveFontFamily(style.getFontFamily(), text);
        int flags = 0;
        if (style.isBold()) {
            flags |= Font.BOLD;
        }
        if (style.isItalic()) {
            flags |= Font.ITALIC;
        }
        Font font = new Font(family, flags, Math.max(1, size));
        double tracking = style.getLetterSpacing();
        if (Math.abs(tracking) > 0.001) {
            Map<TextAttribute, Object> attributes = new HashMap<>();
            attributes.put(TextAttribute.TRACKING, (float) (tracking / Math.max(1, size)));
            font = font.deriveFont(attributes);
        }
        return font;
    }

    /**
     * Resuelve una familia disponible o cae a Dialog/SansSerif de forma predecible.
     * @param requested familia solicitada
     * @param text texto que se quiere representar
     * @return familia disponible y comprensible
     */
    public static String resolveFontFamily(String requested, String text) {
        String candidate = requested == null || requested.trim().isEmpty() ? "Dialog" : requested.trim();
        if (isAvailableFamily(candidate)) {
            if (text == null || text.isEmpty()) {
                return candidate;
            }
            Font test = new Font(candidate, Font.PLAIN, 12);
            if (test.canDisplayUpTo(text) == -1) {
                return candidate;
            }
            // La familia no contiene algunos glifos: probamos Dialog y SansSerif
            for (String fallback : new String[]{"Dialog", "SansSerif"}) {
                Font fallbackFont = new Font(fallback, Font.PLAIN, 12);
                if (fallbackFont.canDisplayUpTo(text) == -1) {
                    return fallback;
                }
            }
            return "Dialog";
        }
        return "Dialog";
    }

    /**
     * Comprueba si una familia de fuente esta instalada.
     * @param family nombre de familia
     * @return true si existe
     */
    private static boolean isAvailableFamily(String family) {
        if (family == null) {
            return false;
        }
        if ("dialog".equalsIgnoreCase(family) || "sansserif".equalsIgnoreCase(family)
                || "serif".equalsIgnoreCase(family) || "monospaced".equalsIgnoreCase(family)) {
            return true;
        }
        for (String available : AVAILABLE_FAMILIES) {
            if (available.equalsIgnoreCase(family)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Carga una vez las familias disponibles del sistema.
     * @return conjunto de nombres en minusculas
     */
    private static Set<String> loadAvailableFamilies() {
        Set<String> families = new HashSet<>();
        try {
            String[] names = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            for (String name : names) {
                if (name != null) {
                    families.add(name.toLowerCase());
                }
            }
        } catch (Throwable error) {
            // En entornos sin fuentes graficas se usara Dialog como fallback
            families.add("dialog");
        }
        return families;
    }

    /**
     * Convierte un color hexadecimal #RRGGBB o #RRGGBBAA a Color de Java2D.
     * @param value color textual
     * @return color valido (negro si es invalido)
     */
    public static Color parseColor(String value) {
        if (value != null) {
            String hex = value.trim();
            if (hex.matches("#[0-9a-fA-F]{6}")) {
                return Color.decode(hex);
            }
            if (hex.matches("#[0-9a-fA-F]{8}")) {
                int r = Integer.parseInt(hex.substring(1, 3), 16);
                int g = Integer.parseInt(hex.substring(3, 5), 16);
                int b = Integer.parseInt(hex.substring(5, 7), 16);
                int a = Integer.parseInt(hex.substring(7, 9), 16);
                return new Color(r, g, b, a);
            }
        }
        return Color.BLACK;
    }

    /**
     * Divide el texto en lineas ajustadas al ancho disponible.
     * @param text texto a dividir
     * @param fm metricas de la fuente actual
     * @param maxWidth ancho maximo en pixeles
     * @param allowWordSplit true para partir palabras que no quepan
     * @return lista de lineas o null si una palabra no cabe y no se permite partirla
     */
    public static List<String> wrapText(String text, FontMetrics fm, int maxWidth, boolean allowWordSplit) {
        // Separamos por palabras para el ajuste normal de espanol/ingles
        String[] words = text == null ? new String[0] : text.split("\\s+");
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (fm.stringWidth(candidate) <= maxWidth) {
                current.setLength(0);
                current.append(candidate);
            } else {
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                if (fm.stringWidth(word) <= maxWidth) {
                    current.append(word);
                } else if (allowWordSplit) {
                    String rest = word;
                    while (!rest.isEmpty()) {
                        int take = rest.length();
                        while (take > 1 && fm.stringWidth(rest.substring(0, take)) > maxWidth) {
                            take--;
                        }
                        lines.add(rest.substring(0, take));
                        rest = rest.substring(take);
                    }
                } else {
                    return null;
                }
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        if (lines.isEmpty()) {
            lines.add("");
        }
        return lines;
    }

    /**
     * Recorta un texto con puntos suspensivos si excede el ancho disponible.
     * @param text texto original
     * @param fm metricas de la fuente
     * @param maxWidth ancho maximo
     * @return texto recortado
     */
    public static String ellipsize(String text, FontMetrics fm, int maxWidth) {
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String result = text;
        while (!result.isEmpty() && fm.stringWidth(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }

    /**
     * Resultado inmutable del ajuste de texto de un bloque.
     */
    public static final class TextLayout {
        // Fuente elegida, metricas, lineas y alto de linea
        public final Font font;
        public final FontMetrics fm;
        public final List<String> lines;
        public final int lineHeight;
        // true si el texto no cabe ni con la fuente minima
        public final boolean overflow;

        /**
         * Crea el resultado del ajuste.
         * @param font fuente elegida
         * @param fm metricas
         * @param lines lineas ajustadas
         * @param lineHeight alto de linea
         * @param overflow true si desborda
         */
        public TextLayout(Font font, FontMetrics fm, List<String> lines, int lineHeight, boolean overflow) {
            this.font = font;
            this.fm = fm;
            this.lines = lines;
            this.lineHeight = lineHeight;
            this.overflow = overflow;
        }
    }
}
