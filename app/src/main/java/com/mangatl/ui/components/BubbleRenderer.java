package com.mangatl.ui.components;

import com.mangatl.models.Bubble;
import com.mangatl.render.PageRenderer;

import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * BubbleRenderer mantiene el contrato legado de composicion de traducciones
 * sobre una imagen limpia y delega el dibujo en el renderer unificado
 * PageRenderer para compartir estilos, ajuste y comportamiento con la
 * exportacion. No depende de JavaFX.
 */
public final class BubbleRenderer {

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private BubbleRenderer() {
        // No se instancia
    }

    /**
     * Compone la imagen base con los textos traducidos de los globos.
     * Si no hay traducciones que dibujar devuelve la misma imagen base.
     * @param base imagen limpia (tras inpainting) de la pagina
     * @param bubbles globos con translatedText
     * @return imagen compuesta o la misma base si no hay traducciones
     */
    public static BufferedImage render(BufferedImage base, List<Bubble> bubbles) {
        // El renderer unificado conserva la identidad de la base cuando no hay textos
        return PageRenderer.renderLegacy(base, bubbles);
    }

    /**
     * Divide el texto en lineas ajustadas al ancho disponible.
     * Se conserva como metodo privado por compatibilidad con pruebas existentes.
     * @param text texto a dividir
     * @param fm metricas de la fuente actual
     * @param maxWidth ancho maximo en pixeles
     * @param allowWordSplit true para partir palabras que no quepan
     * @return lista de lineas o null si una palabra no cabe y no se permite partirla
     */
    private static List<String> wrapText(String text, FontMetrics fm, int maxWidth, boolean allowWordSplit) {
        return PageRenderer.wrapText(text, fm, maxWidth, allowWordSplit);
    }
}
