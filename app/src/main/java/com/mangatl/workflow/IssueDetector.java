package com.mangatl.workflow;

import com.mangatl.models.BlockState;
import com.mangatl.models.Bubble;
import com.mangatl.models.Page;
import com.mangatl.models.TextStyle;
import com.mangatl.render.PageRenderer;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * IssueDetector localiza bloques sin traducir y textos que desbordan su caja
 * usando el mismo ajuste tipografico que el renderer unificado.
 */
public final class IssueDetector {

    /**
     * Constructor privado: clase utilitaria sin estado.
     */
    private IssueDetector() {
        // No se instancia
    }

    /**
     * Analiza todos los bloques de una pagina y devuelve las incidencias.
     * @param page pagina a analizar (puede ser null)
     * @return lista de incidencias ordenada por bloque
     */
    public static List<PageIssue> detect(Page page) {
        List<PageIssue> issues = new ArrayList<>();
        if (page == null) {
            return issues;
        }
        int index = page.getIndex();
        for (Bubble bubble : page.getBubbles()) {
            if (bubble == null || !bubble.isVisible()
                    || bubble.getState() == BlockState.IGNORED) {
                continue;
            }
            String translated = bubble.getTranslatedText();
            if (translated == null || translated.trim().isEmpty()) {
                issues.add(new PageIssue(index, bubble.getId(), PageIssue.Type.UNTRANSLATED,
                        "Bloque sin traduccion"));
                continue;
            }
            if (bubble.getWidth() <= 0 || bubble.getHeight() <= 0) {
                continue;
            }
            if (overflows(translated, bubble.getWidth(), bubble.getHeight(), bubble.getStyle())) {
                issues.add(new PageIssue(index, bubble.getId(), PageIssue.Type.OVERFLOW,
                        "El texto no cabe en el bloque"));
            }
        }
        return issues;
    }

    /**
     * Comprueba si un texto desborda su caja con el ajuste actual.
     * @param text texto traducido
     * @param width ancho de la caja
     * @param height alto de la caja
     * @param style estilo tipografico
     * @return true si el layout marca desbordamiento
     */
    public static boolean overflows(String text, int width, int height, TextStyle style) {
        if (text == null || text.trim().isEmpty() || width <= 0 || height <= 0) {
            return false;
        }
        TextStyle safeStyle = style != null ? style : new TextStyle();
        int padding = Math.max(0, safeStyle.getPadding());
        int innerWidth = Math.max(1, width - padding * 2);
        int innerHeight = Math.max(1, height - padding * 2);
        // Usamos una imagen minima solo como contexto de metricas de fuente
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scratch.createGraphics();
        try {
            PageRenderer.TextLayout layout = PageRenderer.layoutText(
                    g, text.trim(), innerWidth, innerHeight, safeStyle);
            return layout.overflow;
        } finally {
            g.dispose();
        }
    }
}
