package com.mangatl.ui.components;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

import java.awt.image.BufferedImage;

/**
 * ImageUtils convierte imagenes AWT (BufferedImage) en imagenes JavaFX (Image)
 * para poder mostrarlas en las pantallas del editor sin depender del modulo
 * javafx-swing.
 */
public final class ImageUtils {

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private ImageUtils() {
        // No se instancia
    }

    /**
     * Convierte una BufferedImage en una imagen JavaFX.
     * @param source imagen AWT de origen (puede ser null)
     * @return imagen JavaFX equivalente o null si la entrada es null
     */
    public static Image toFxImage(BufferedImage source) {
        // Protegemos contra entradas nulas
        if (source == null) {
            return null;
        }
        int width = source.getWidth();
        int height = source.getHeight();
        // Creamos la imagen JavaFX del mismo tamano
        WritableImage target = new WritableImage(width, height);
        PixelWriter writer = target.getPixelWriter();
        int[] row = new int[width];
        // Copiamos fila por fila usando formato ARGB no premultiplicado
        for (int y = 0; y < height; y++) {
            source.getRGB(0, y, width, 1, row, 0, width);
            writer.setPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), row, 0, width);
        }
        return target;
    }
}
