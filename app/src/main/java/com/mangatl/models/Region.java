package com.mangatl.models;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Region representa una geometria en coordenadas de la imagen original.
 * Soporta rectangulos y, de forma opcional, poligonos para futuras mascaras.
 */
public class Region {

    // Identificador estable de la region (puede coincidir con el bloque relacionado)
    private String id;
    // Rectangulo en pixeles de imagen original
    private double x;
    private double y;
    private double width;
    private double height;
    // Poligono opcional como lista de puntos {x, y}
    private final List<double[]> polygon;

    /**
     * Crea una region rectangular vacia.
     */
    public Region() {
        // Valores neutros para serializacion
        this.id = null;
        this.x = 0;
        this.y = 0;
        this.width = 1;
        this.height = 1;
        this.polygon = new ArrayList<>();
    }

    /**
     * Crea una region rectangular con identificador y geometria.
     * @param id identificador de la region
     * @param x coordenada X en pixeles de imagen
     * @param y coordenada Y en pixeles de imagen
     * @param width ancho positivo
     * @param height alto positivo
     */
    public Region(String id, double x, double y, double width, double height) {
        // Normalizamos la geometria para garantizar dimensiones positivas
        this.id = id;
        this.x = x;
        this.y = y;
        this.width = Math.max(1.0, width);
        this.height = Math.max(1.0, height);
        this.polygon = new ArrayList<>();
    }

    /**
     * Devuelve el identificador de la region.
     * @return id o null
     */
    public String getId() {
        return id;
    }

    /**
     * Establece el identificador de la region.
     * @param id nuevo identificador
     */
    public void setId(String id) {
        this.id = id;
    }

    /**
     * Devuelve la coordenada X.
     * @return x en pixeles
     */
    public double getX() {
        return x;
    }

    /**
     * Establece la coordenada X.
     * @param x nueva coordenada
     */
    public void setX(double x) {
        this.x = x;
    }

    /**
     * Devuelve la coordenada Y.
     * @return y en pixeles
     */
    public double getY() {
        return y;
    }

    /**
     * Establece la coordenada Y.
     * @param y nueva coordenada
     */
    public void setY(double y) {
        this.y = y;
    }

    /**
     * Devuelve el ancho de la region.
     * @return ancho en pixeles
     */
    public double getWidth() {
        return width;
    }

    /**
     * Establece el ancho de la region (minimo 1).
     * @param width nuevo ancho
     */
    public void setWidth(double width) {
        this.width = Math.max(1.0, width);
    }

    /**
     * Devuelve el alto de la region.
     * @return alto en pixeles
     */
    public double getHeight() {
        return height;
    }

    /**
     * Establece el alto de la region (minimo 1).
     * @param height nuevo alto
     */
    public void setHeight(double height) {
        this.height = Math.max(1.0, height);
    }

    /**
     * Devuelve una copia inmutable de los puntos del poligono opcional.
     * @return lista de puntos {x, y}
     */
    public List<double[]> getPolygon() {
        // Copiamos cada punto para que el llamador no modifique el estado interno
        List<double[]> copy = new ArrayList<>();
        for (double[] point : polygon) {
            copy.add(new double[]{point[0], point[1]});
        }
        return Collections.unmodifiableList(copy);
    }

    /**
     * Asigna un poligono opcional a la region.
     * @param points lista de puntos {x, y} (puede ser null)
     */
    public void setPolygon(List<double[]> points) {
        // Reemplazamos el poligono actual conservando copias defensivas
        this.polygon.clear();
        if (points != null) {
            for (double[] point : points) {
                if (point != null && point.length >= 2) {
                    this.polygon.add(new double[]{point[0], point[1]});
                }
            }
        }
    }

    /**
     * Limita la geometria rectangular a los limites de una imagen.
     * @param imageWidth ancho de la imagen
     * @param imageHeight alto de la imagen
     * @return nueva region recortada dentro de la imagen
     */
    public Region clampedTo(double imageWidth, double imageHeight) {
        // Calculamos una caja segura con dimensiones positivas dentro de la imagen
        double maxW = Math.max(1.0, imageWidth);
        double maxH = Math.max(1.0, imageHeight);
        double nx = Math.max(0.0, Math.min(x, maxW - 1.0));
        double ny = Math.max(0.0, Math.min(y, maxH - 1.0));
        double nw = Math.max(1.0, Math.min(width, maxW - nx));
        double nh = Math.max(1.0, Math.min(height, maxH - ny));
        Region result = new Region(id, nx, ny, nw, nh);
        result.setPolygon(polygon);
        return result;
    }

    /**
     * Devuelve true si la geometria es valida (dimensiones positivas y valores finitos).
     * @return true si es valida
     */
    public boolean isValid() {
        // Rechazamos NaN, infinitos y dimensiones no positivas
        return Double.isFinite(x) && Double.isFinite(y)
                && Double.isFinite(width) && Double.isFinite(height)
                && width > 0 && height > 0;
    }

    /**
     * Crea una copia independiente de la region.
     * @return copia de la region
     */
    public Region copy() {
        // Duplicamos todos los campos incluyendo el poligono opcional
        Region copy = new Region(id, x, y, width, height);
        copy.setPolygon(polygon);
        return copy;
    }
}
