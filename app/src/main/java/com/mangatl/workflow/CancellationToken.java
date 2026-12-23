package com.mangatl.workflow;

/**
 * CancellationToken permite cancelar de forma cooperativa procesos por lotes
 * sin interrumpir abruptamente el hilo ni corromper paginas ya terminadas.
 */
public final class CancellationToken {

    // Marca volatil visible desde el hilo de la interfaz y el hilo de trabajo
    private volatile boolean cancelled = false;

    /**
     * Solicita la cancelacion del proceso.
     */
    public void cancel() {
        cancelled = true;
    }

    /**
     * Indica si la cancelacion fue solicitada.
     * @return true si debe detenerse el lote
     */
    public boolean isCancelled() {
        return cancelled;
    }
}
