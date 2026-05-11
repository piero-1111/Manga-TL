package com.mangatl.providers.ocr;

// Importamos Bubble para tipar los globos detectados por cada provider de OCR.
import com.mangatl.models.Bubble;

// Importamos List para devolver una coleccion ordenada de globos detectados.
import java.util.List;

/**
 * OcrProvider define el contrato comun para todos los providers de OCR de la aplicacion.
 * Esta interfaz encarna el patron Strategy para intercambiar implementaciones sin tocar el flujo principal.
 */
public interface OcrProvider {

    /**
     * Recibe una imagen en base64 y devuelve la lista de globos detectados en esa imagen.
     * @param imageBase64 imagen codificada en base64 que sera analizada por OCR
     * @return lista de Bubble con los globos detectados en la imagen
     */
    List<Bubble> detectBubbles(String imageBase64);
}