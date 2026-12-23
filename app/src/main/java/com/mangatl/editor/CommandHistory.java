package com.mangatl.editor;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * CommandHistory mantiene las pilas de undo/redo con un limite configurable
 * para controlar el uso de memoria. El historial es por pagina/documento.
 */
public class CommandHistory {

    // Tamano maximo por defecto del historial
    public static final int DEFAULT_MAX_SIZE = 100;
    // Limite configurado
    private final int maxSize;
    // Pilas de comandos ya ejecutados y deshechos
    private final Deque<EditorCommand> undoStack = new ArrayDeque<>();
    private final Deque<EditorCommand> redoStack = new ArrayDeque<>();

    /**
     * Crea un historial con el limite por defecto.
     */
    public CommandHistory() {
        this(DEFAULT_MAX_SIZE);
    }

    /**
     * Crea un historial con un limite concreto.
     * @param maxSize numero maximo de comandos recordados
     */
    public CommandHistory(int maxSize) {
        this.maxSize = Math.max(1, maxSize);
    }

    /**
     * Ejecuta un comando nuevo y lo guarda en la pila de undo.
     * Ejecutar un comando limpia la pila de redo.
     * @param command comando a ejecutar
     * @param action accion de ejecucion (normalmente command::execute)
     */
    public void execute(EditorCommand command, Runnable action) {
        if (command == null) {
            return;
        }
        action.run();
        undoStack.push(command);
        redoStack.clear();
        while (undoStack.size() > maxSize) {
            undoStack.removeLast();
        }
    }

    /**
     * Ejecuta el comando indicado con su propio execute().
     * @param command comando a ejecutar
     */
    public void execute(EditorCommand command) {
        execute(command, command == null ? () -> { } : command::execute);
    }

    /**
     * Deshace el ultimo comando y lo mueve a la pila de redo.
     * @return true si se deshizo algo
     */
    public boolean undo() {
        if (undoStack.isEmpty()) {
            return false;
        }
        EditorCommand command = undoStack.pop();
        command.undo();
        redoStack.push(command);
        return true;
    }

    /**
     * Rehace el ultimo comando deshecho.
     * @return true si se rehizo algo
     */
    public boolean redo() {
        if (redoStack.isEmpty()) {
            return false;
        }
        EditorCommand command = redoStack.pop();
        command.execute();
        undoStack.push(command);
        return true;
    }

    /**
     * Indica si hay comandos para deshacer.
     * @return true si canUndo
     */
    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    /**
     * Indica si hay comandos para rehacer.
     * @return true si canRedo
     */
    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    /**
     * Devuelve la descripcion del proximo comando a deshacer sin ejecutarlo.
     * @return descripcion o null si no hay nada que deshacer
     */
    public String peekUndoDescription() {
        return undoStack.isEmpty() ? null : undoStack.peek().description();
    }

    /**
     * Devuelve la descripcion del proximo comando a rehacer sin ejecutarlo.
     * @return descripcion o null si no hay nada que rehacer
     */
    public String peekRedoDescription() {
        return redoStack.isEmpty() ? null : redoStack.peek().description();
    }

    /**
     * Limpia todo el historial (por ejemplo al reprocesar o cerrar la pagina).
     */
    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    /**
     * Devuelve el numero de comandos disponibles para deshacer.
     * @return cantidad en pila
     */
    public int getUndoSize() {
        return undoStack.size();
    }

    /**
     * Devuelve el limite maximo configurado.
     * @return maximo de comandos
     */
    public int getMaxSize() {
        return maxSize;
    }
}
