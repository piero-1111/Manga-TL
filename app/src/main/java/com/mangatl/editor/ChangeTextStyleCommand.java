package com.mangatl.editor;

import com.mangatl.models.Bubble;
import com.mangatl.models.TextStyle;

/**
 * ChangeTextStyleCommand aplica un estilo tipografico nuevo a un bloque.
 */
public class ChangeTextStyleCommand implements EditorCommand {

    private final Bubble bubble;
    private final TextStyle oldStyle;
    private final TextStyle newStyle;

    /**
     * Crea el comando de cambio de estilo.
     * @param bubble bloque objetivo
     * @param oldStyle estilo anterior (se copia)
     * @param newStyle estilo nuevo (se copia)
     */
    public ChangeTextStyleCommand(Bubble bubble, TextStyle oldStyle, TextStyle newStyle) {
        this.bubble = bubble;
        this.oldStyle = oldStyle != null ? oldStyle.copy() : new TextStyle();
        this.newStyle = newStyle != null ? newStyle.copy() : new TextStyle();
    }

    @Override
    public void execute() {
        if (bubble != null) {
            bubble.setStyle(newStyle);
        }
    }

    @Override
    public void undo() {
        if (bubble != null) {
            bubble.setStyle(oldStyle);
        }
    }

    @Override
    public String description() {
        return "Change text style";
    }
}
