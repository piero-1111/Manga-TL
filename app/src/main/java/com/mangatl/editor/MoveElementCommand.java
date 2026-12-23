package com.mangatl.editor;

import com.mangatl.models.Bubble;

/**
 * MoveElementCommand mueve un bloque a nuevas coordenadas de imagen.
 * Un arrastre completo se agrupa en un solo comando al soltar el raton.
 */
public class MoveElementCommand implements EditorCommand {

    private final Bubble bubble;
    private final int oldX;
    private final int oldY;
    private final int newX;
    private final int newY;

    /**
     * Crea el comando de movimiento.
     * @param bubble bloque a mover
     * @param oldX x original
     * @param oldY y original
     * @param newX x nuevo
     * @param newY y nuevo
     */
    public MoveElementCommand(Bubble bubble, int oldX, int oldY, int newX, int newY) {
        this.bubble = bubble;
        this.oldX = oldX;
        this.oldY = oldY;
        this.newX = newX;
        this.newY = newY;
    }

    @Override
    public void execute() {
        if (bubble != null) {
            bubble.setX(newX);
            bubble.setY(newY);
        }
    }

    @Override
    public void undo() {
        if (bubble != null) {
            bubble.setX(oldX);
            bubble.setY(oldY);
        }
    }

    @Override
    public String description() {
        return "Move element";
    }
}
