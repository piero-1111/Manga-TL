package com.mangatl.editor;

/**
 * CoordinateMapper centraliza la conversion entre coordenadas de imagen original
 * (pixeles) y coordenadas del lienzo/ventana, incluyendo letterboxing
 * (preserveRatio), zoom y desplazamiento sin modificar las coordenadas del documento.
 * No depende de JavaFX para poder probarse de forma aislada.
 */
public final class CoordinateMapper {

    // Dimensiones de la imagen original en pixeles
    private final int imageWidth;
    private final int imageHeight;
    // Dimensiones del viewport del lienzo en pixeles de pantalla
    private final double viewportWidth;
    private final double viewportHeight;
    // Factor de zoom relativo al ajuste (fit)
    private final double zoom;
    // Desplazamiento de pan en coordenadas de pantalla
    private final double panX;
    private final double panY;

    /**
     * Crea un mapper en modo fit (zoom 1, sin pan).
     * @param imageWidth ancho de la imagen original
     * @param imageHeight alto de la imagen original
     * @param viewportWidth ancho visible del lienzo
     * @param viewportHeight alto visible del lienzo
     */
    public CoordinateMapper(int imageWidth, int imageHeight, double viewportWidth, double viewportHeight) {
        this(imageWidth, imageHeight, viewportWidth, viewportHeight, 1.0, 0.0, 0.0);
    }

    /**
     * Crea un mapper completo.
     * @param imageWidth ancho de la imagen
     * @param imageHeight alto de la imagen
     * @param viewportWidth ancho del viewport
     * @param viewportHeight alto del viewport
     * @param zoom factor de zoom (>= 0.1)
     * @param panX desplazamiento horizontal en pantalla
     * @param panY desplazamiento vertical en pantalla
     */
    public CoordinateMapper(int imageWidth, int imageHeight, double viewportWidth, double viewportHeight,
                            double zoom, double panX, double panY) {
        this.imageWidth = Math.max(1, imageWidth);
        this.imageHeight = Math.max(1, imageHeight);
        this.viewportWidth = Math.max(1.0, viewportWidth);
        this.viewportHeight = Math.max(1.0, viewportHeight);
        this.zoom = Math.max(0.05, zoom);
        this.panX = panX;
        this.panY = panY;
    }

    /**
     * Devuelve una copia con otro viewport.
     * @param width nuevo ancho de viewport
     * @param height nuevo alto de viewport
     * @return nuevo mapper
     */
    public CoordinateMapper withViewport(double width, double height) {
        return new CoordinateMapper(imageWidth, imageHeight, width, height, zoom, panX, panY);
    }

    /**
     * Devuelve una copia con otro zoom (limitado a 0.1..16).
     * @param newZoom nuevo factor de zoom
     * @return nuevo mapper
     */
    public CoordinateMapper withZoom(double newZoom) {
        double clamped = Math.max(0.1, Math.min(16.0, newZoom));
        return new CoordinateMapper(imageWidth, imageHeight, viewportWidth, viewportHeight,
                clamped, panX, panY);
    }

    /**
     * Devuelve una copia con otro desplazamiento de pan.
     * @param newPanX pan horizontal
     * @param newPanY pan vertical
     * @return nuevo mapper
     */
    public CoordinateMapper withPan(double newPanX, double newPanY) {
        return new CoordinateMapper(imageWidth, imageHeight, viewportWidth, viewportHeight,
                zoom, newPanX, newPanY);
    }

    /**
     * Devuelve la escala de imagen a pantalla aplicando letterboxing y zoom.
     * @return escala en pixeles de pantalla por pixel de imagen
     */
    public double getScale() {
        double fit = Math.min(viewportWidth / imageWidth, viewportHeight / imageHeight);
        return fit * zoom;
    }

    /**
     * Devuelve el offset X de la imagen dentro del viewport (letterbox + pan).
     * @return offset en pixeles de pantalla
     */
    public double getOffsetX() {
        return (viewportWidth - imageWidth * getScale()) / 2.0 + panX;
    }

    /**
     * Devuelve el offset Y de la imagen dentro del viewport (letterbox + pan).
     * @return offset en pixeles de pantalla
     */
    public double getOffsetY() {
        return (viewportHeight - imageHeight * getScale()) / 2.0 + panY;
    }

    /**
     * Convierte un punto de imagen a pantalla.
     * @param imageX x en pixeles de imagen
     * @param imageY y en pixeles de imagen
     * @return arreglo {screenX, screenY}
     */
    public double[] imageToScreen(double imageX, double imageY) {
        double scale = getScale();
        return new double[]{getOffsetX() + imageX * scale, getOffsetY() + imageY * scale};
    }

    /**
     * Convierte un punto de pantalla a imagen.
     * @param screenX x en pantalla
     * @param screenY y en pantalla
     * @return arreglo {imageX, imageY}
     */
    public double[] screenToImage(double screenX, double screenY) {
        double scale = getScale();
        return new double[]{(screenX - getOffsetX()) / scale, (screenY - getOffsetY()) / scale};
    }

    /**
     * Limita un punto a los limites de la imagen.
     * @param imageX x en imagen
     * @param imageY y en imagen
     * @return punto limitado {x, y}
     */
    public double[] clampToImage(double imageX, double imageY) {
        return new double[]{
                Math.max(0.0, Math.min(imageWidth, imageX)),
                Math.max(0.0, Math.min(imageHeight, imageY))
        };
    }

    /**
     * Convierte un rectangulo de imagen a pantalla.
     * @param x x en imagen
     * @param y y en imagen
     * @param width ancho en imagen
     * @param height alto en imagen
     * @return arreglo {screenX, screenY, screenWidth, screenHeight}
     */
    public double[] imageRectToScreen(double x, double y, double width, double height) {
        double[] topLeft = imageToScreen(x, y);
        double scale = getScale();
        return new double[]{topLeft[0], topLeft[1], width * scale, height * scale};
    }

    /**
     * Convierte un rectangulo de pantalla a imagen, normalizando direccion.
     * @param x1 x inicial en pantalla
     * @param y1 y inicial en pantalla
     * @param x2 x final en pantalla
     * @param y2 y final en pantalla
     * @return arreglo {imageX, imageY, imageWidth, imageHeight} limitado a la imagen
     */
    public double[] screenRectToImage(double x1, double y1, double x2, double y2) {
        double[] p1 = screenToImage(Math.min(x1, x2), Math.min(y1, y2));
        double[] p2 = screenToImage(Math.max(x1, x2), Math.max(y1, y2));
        double[] topLeft = clampToImage(p1[0], p1[1]);
        double[] bottomRight = clampToImage(p2[0], p2[1]);
        return clampImageRect(topLeft[0], topLeft[1],
                Math.max(0.0, bottomRight[0] - topLeft[0]),
                Math.max(0.0, bottomRight[1] - topLeft[1]), 1.0, 1.0);
    }

    /**
     * Limita un rectangulo a la imagen y garantiza dimensiones minimas.
     * @param x x propuesto
     * @param y y propuesto
     * @param width ancho propuesto
     * @param height alto propuesto
     * @param minWidth ancho minimo
     * @param minHeight alto minimo
     * @return arreglo {x, y, width, height} valido dentro de la imagen
     */
    public double[] clampImageRect(double x, double y, double width, double height,
                                   double minWidth, double minHeight) {
        double minW = Math.max(1.0, Math.min(minWidth, imageWidth));
        double minH = Math.max(1.0, Math.min(minHeight, imageHeight));
        // Los valores no finitos se normalizan al minimo para no propagar NaN
        double requestedW = Double.isFinite(width) ? width : minW;
        double requestedH = Double.isFinite(height) ? height : minH;
        double requestedX = Double.isFinite(x) ? x : 0.0;
        double requestedY = Double.isFinite(y) ? y : 0.0;
        double w = Math.max(minW, Math.min(requestedW, imageWidth));
        double h = Math.max(minH, Math.min(requestedH, imageHeight));
        double nx;
        double ny;
        // Si el rectangulo ocupa todo el ancho/alto, queda anclado al origen;
        // si no, conservamos su posicion y recortamos el exceso contra el borde
        if (w >= imageWidth) {
            nx = 0.0;
            w = imageWidth;
        } else {
            nx = Math.max(0.0, Math.min(requestedX, imageWidth - minW));
            w = Math.max(minW, Math.min(w, imageWidth - nx));
        }
        if (h >= imageHeight) {
            ny = 0.0;
            h = imageHeight;
        } else {
            ny = Math.max(0.0, Math.min(requestedY, imageHeight - minH));
            h = Math.max(minH, Math.min(h, imageHeight - ny));
        }
        return new double[]{nx, ny, Math.max(1.0, w), Math.max(1.0, h)};
    }

    /**
     * Devuelve el ancho de la imagen original.
     * @return ancho en pixeles
     */
    public int getImageWidth() {
        return imageWidth;
    }

    /**
     * Devuelve el alto de la imagen original.
     * @return alto en pixeles
     */
    public int getImageHeight() {
        return imageHeight;
    }

    /**
     * Devuelve el zoom actual.
     * @return factor de zoom
     */
    public double getZoom() {
        return zoom;
    }
}
