package com.mangatl.editor;

import com.mangatl.models.Bubble;

/**
 * ResizeElementCommand cambia posicion y tamano de un bloque (redimensionado).
 */
public class ResizeElementCommand implements EditorCommand {

    private final Bubble bubble;
    private final int oldX;
    private final int oldY;
    private final int oldWidth;
    private final int oldHeight;
    private final int newX;
    private final int newY;
    private final int newWidth;
    private final int newHeight;

    /**
     * Crea el comando de redimensionado.
     * @param bubble bloque objetivo
     * @param oldX x anterior
     * @param oldY y anterior
     * @param oldWidth ancho anterior
     * @param oldHeight alto anterior
     * @param newX x nuevo
     * @param newY y nuevo
     * @param newWidth ancho nuevo
     * @param newHeight alto nuevo
     */
    public ResizeElementCommand(Bubble bubble, int oldX, int oldY, int oldWidth, int oldHeight,
                                int newX, int newY, int newWidth, int newHeight) {
        this.bubble = bubble;
        this.oldX = oldX;
        this.oldY = oldY;
        this.oldWidth = oldWidth;
        this.oldHeight = oldHeight;
        this.newX = newX;
        this.newY = newY;
        this.newWidth = newWidth;
        this.newHeight = newHeight;
    }

    @Override
    public void execute() {
        apply(newX, newY, newWidth, newHeight);
    }

    @Override
    public void undo() {
        apply(oldX, oldY, oldWidth, oldHeight);
    }

    private void apply(int x, int y, int width, int height) {
        if (bubble != null) {
            bubble.setX(x);
            bubble.setY(y);
            bubble.setWidth(Math.max(1, width));
            bubble.setHeight(Math.max(1, height));
        }
    }

    @Override
    public String description() {
        return "Resize element";
    }
}
