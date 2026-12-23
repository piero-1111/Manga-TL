package com.mangatl.models;

/**
 * TextStyle agrupa las propiedades tipograficas de un bloque de texto traducido.
 * Los valores por defecto reproducen el estilo seguro usado por BubbleRenderer.
 */
public class TextStyle {

    // Familia de fuente instalada o fallback de Java2D
    private String fontFamily;
    // Tamano de fuente; 0 significa ajuste automatico dentro de la caja
    private int fontSize;
    // Color del texto en formato hexadecimal #RRGGBB
    private String color;
    // Estilo de fuente
    private boolean bold;
    private boolean italic;
    // Alineacion horizontal y vertical (left/center/right, top/middle/bottom)
    private String horizontalAlignment;
    private String verticalAlignment;
    // Interlineado como multiplicador y espaciado extra entre caracteres
    private double lineSpacing;
    private double letterSpacing;
    // Margen interior en pixeles
    private int padding;
    // Rotacion en grados alrededor del centro del bloque
    private double rotation;

    /**
     * Crea un estilo con valores seguros por defecto.
     */
    public TextStyle() {
        // Valores compatibles con el renderer existente: negrita negra centrada
        this.fontFamily = "Dialog";
        this.fontSize = 0;
        this.color = "#000000";
        this.bold = true;
        this.italic = false;
        this.horizontalAlignment = "center";
        this.verticalAlignment = "middle";
        this.lineSpacing = 1.0;
        this.letterSpacing = 0.0;
        this.padding = 5;
        this.rotation = 0.0;
    }

    /**
     * Devuelve la familia de fuente.
     * @return nombre de familia
     */
    public String getFontFamily() {
        return fontFamily;
    }

    /**
     * Establece la familia de fuente (usa Dialog si es vacia).
     * @param fontFamily familia de fuente
     */
    public void setFontFamily(String fontFamily) {
        this.fontFamily = fontFamily == null || fontFamily.trim().isEmpty() ? "Dialog" : fontFamily.trim();
    }

    /**
     * Devuelve el tamano de fuente (0 = ajuste automatico).
     * @return tamano en puntos
     */
    public int getFontSize() {
        return fontSize;
    }

    /**
     * Establece el tamano de fuente; valores menores o iguales a 0 usan ajuste automatico.
     * @param fontSize tamano en puntos
     */
    public void setFontSize(int fontSize) {
        this.fontSize = Math.max(0, Math.min(200, fontSize));
    }

    /**
     * Devuelve el color hexadecimal del texto.
     * @return color #RRGGBB
     */
    public String getColor() {
        return color;
    }

    /**
     * Establece el color hexadecimal del texto.
     * @param color color #RRGGBB o #RRGGBBAA
     */
    public void setColor(String color) {
        // Validamos un formato hexadecimal basico para evitar colores invalidos
        if (color != null && color.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
            this.color = color;
        } else {
            this.color = "#000000";
        }
    }

    /**
     * Indica si el texto es negrita.
     * @return true para negrita
     */
    public boolean isBold() {
        return bold;
    }

    /**
     * Establece negrita.
     * @param bold true para negrita
     */
    public void setBold(boolean bold) {
        this.bold = bold;
    }

    /**
     * Indica si el texto es cursiva.
     * @return true para cursiva
     */
    public boolean isItalic() {
        return italic;
    }

    /**
     * Establece cursiva.
     * @param italic true para cursiva
     */
    public void setItalic(boolean italic) {
        this.italic = italic;
    }

    /**
     * Devuelve la alineacion horizontal.
     * @return left, center o right
     */
    public String getHorizontalAlignment() {
        return horizontalAlignment;
    }

    /**
     * Establece la alineacion horizontal.
     * @param horizontalAlignment left, center o right
     */
    public void setHorizontalAlignment(String horizontalAlignment) {
        this.horizontalAlignment = normalizeAlignment(horizontalAlignment, "center");
    }

    /**
     * Devuelve la alineacion vertical.
     * @return top, middle o bottom
     */
    public String getVerticalAlignment() {
        return verticalAlignment;
    }

    /**
     * Establece la alineacion vertical.
     * @param verticalAlignment top, middle o bottom
     */
    public void setVerticalAlignment(String verticalAlignment) {
        this.verticalAlignment = normalizeAlignment(verticalAlignment, "middle");
    }

    /**
     * Devuelve el multiplicador de interlineado.
     * @return interlineado
     */
    public double getLineSpacing() {
        return lineSpacing;
    }

    /**
     * Establece el multiplicador de interlineado.
     * @param lineSpacing valor entre 0.5 y 5.0
     */
    public void setLineSpacing(double lineSpacing) {
        this.lineSpacing = Math.max(0.5, Math.min(5.0, lineSpacing));
    }

    /**
     * Devuelve el espaciado extra entre caracteres.
     * @return espaciado en pixeles
     */
    public double getLetterSpacing() {
        return letterSpacing;
    }

    /**
     * Establece el espaciado extra entre caracteres.
     * @param letterSpacing valor entre -5 y 20
     */
    public void setLetterSpacing(double letterSpacing) {
        this.letterSpacing = Math.max(-5.0, Math.min(20.0, letterSpacing));
    }

    /**
     * Devuelve el margen interior en pixeles.
     * @return padding
     */
    public int getPadding() {
        return padding;
    }

    /**
     * Establece el margen interior en pixeles.
     * @param padding valor entre 0 y 100
     */
    public void setPadding(int padding) {
        this.padding = Math.max(0, Math.min(100, padding));
    }

    /**
     * Devuelve la rotacion en grados.
     * @return rotacion
     */
    public double getRotation() {
        return rotation;
    }

    /**
     * Establece la rotacion en grados.
     * @param rotation rotacion normalizada a -360..360
     */
    public void setRotation(double rotation) {
        this.rotation = Math.max(-360.0, Math.min(360.0, rotation));
    }

    /**
     * Crea una copia independiente del estilo.
     * @return copia de TextStyle
     */
    public TextStyle copy() {
        // Duplicamos cada propiedad tipografica
        TextStyle copy = new TextStyle();
        copy.fontFamily = fontFamily;
        copy.fontSize = fontSize;
        copy.color = color;
        copy.bold = bold;
        copy.italic = italic;
        copy.horizontalAlignment = horizontalAlignment;
        copy.verticalAlignment = verticalAlignment;
        copy.lineSpacing = lineSpacing;
        copy.letterSpacing = letterSpacing;
        copy.padding = padding;
        copy.rotation = rotation;
        return copy;
    }

    /**
     * Normaliza un valor de alineacion a las opciones permitidas.
     * @param value valor recibido
     * @param fallback valor por defecto
     * @return valor normalizado
     */
    private static String normalizeAlignment(String value, String fallback) {
        // Aceptamos solo valores conocidos en minusculas
        if (value == null) {
            return fallback;
        }
        String normalized = value.trim().toLowerCase();
        switch (normalized) {
            case "left":
            case "center":
            case "right":
            case "top":
            case "middle":
            case "bottom":
                return normalized;
            default:
                return fallback;
        }
    }
}
