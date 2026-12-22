package com.mangatl.providers.ocr;

import com.mangatl.exceptions.OcrException;
import com.mangatl.models.Bubble;

import java.util.List;

/**
 * OcrProvider define el contrato comun para todos los providers de OCR de la aplicacion.
 * Esta interfaz encarna el patron Strategy para intercambiar implementaciones sin tocar
 * el flujo principal de traduccion.
 */
public interface OcrProvider {

    /**
     * Recibe una imagen en base64 y devuelve la lista de globos detectados en esa imagen.
     * @param imageBase64 imagen codificada en base64 que sera analizada por OCR
     * @return lista de Bubble con los globos detectados en la imagen
     * @throws OcrException si el motor de OCR falla o no esta disponible
     */
    List<Bubble> detectBubbles(String imageBase64) throws OcrException;

    /**
     * Devuelve el codigo de idioma que soporta este provider.
     * @return "ja" para japones o "ko" para coreano
     */
    String getSupportedLanguage();
}
