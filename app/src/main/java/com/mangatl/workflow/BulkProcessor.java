package com.mangatl.workflow;

import com.mangatl.models.Page;
import com.mangatl.models.WorkflowStage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * BulkProcessor ejecuta una tarea por pagina de forma secuencial y tolerante a
 * fallos: una pagina con error se marca y se continua con las demas, y la
 * cancelacion se atiende entre paginas sin tocar las ya completadas.
 */
public final class BulkProcessor {

    /**
     * Tarea aplicable a una pagina individual.
     */
    @FunctionalInterface
    public interface PageTask {
        /**
         * Procesa una pagina.
         * @param page pagina a procesar
         * @throws Exception si la pagina falla
         */
        void process(Page page) throws Exception;
    }

    /**
     * Observador opcional de progreso y errores por pagina.
     */
    public interface Listener {
        /**
         * Informa del inicio de una pagina.
         * @param page pagina que comienza
         * @param position indice 0-based dentro del lote
         * @param total total de paginas
         */
        default void onPageStarted(Page page, int position, int total) {
        }

        /**
         * Informa del resultado de una pagina.
         * @param page pagina terminada o fallida
         * @param position indice 0-based
         * @param total total de paginas
         * @param error error ocurrido o null si fue exitosa
         */
        default void onPageFinished(Page page, int position, int total, Exception error) {
        }
    }

    /**
     * Resultado inmutable de un lote.
     */
    public static final class Result {
        // Paginas completadas correctamente
        private final List<Page> succeeded;
        // Errores por indice de pagina
        private final Map<Integer, String> errors;
        // true si se cancelo antes de terminar
        private final boolean cancelled;

        /**
         * Crea el resultado.
         * @param succeeded paginas exitosas
         * @param errors errores por indice
         * @param cancelled estado de cancelacion
         */
        public Result(List<Page> succeeded, Map<Integer, String> errors, boolean cancelled) {
            this.succeeded = Collections.unmodifiableList(new ArrayList<>(succeeded));
            this.errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
            this.cancelled = cancelled;
        }

        /**
         * Devuelve las paginas completadas.
         * @return lista inmutable
         */
        public List<Page> getSucceeded() {
            return succeeded;
        }

        /**
         * Devuelve los errores por indice de pagina.
         * @return mapa inmutable
         */
        public Map<Integer, String> getErrors() {
            return errors;
        }

        /**
         * Indica si el lote fue cancelado.
         * @return true si se cancelo
         */
        public boolean isCancelled() {
            return cancelled;
        }
    }

    /**
     * Constructor privado: clase utilitaria.
     */
    private BulkProcessor() {
        // No se instancia
    }

    /**
     * Procesa las paginas en orden, aislando fallos y respetando cancelacion.
     * @param pages paginas a procesar
     * @param task tarea por pagina
     * @param token token de cancelacion (puede ser null)
     * @param listener observador opcional
     * @return resultado con exitos, errores y estado de cancelacion
     */
    public static Result process(List<Page> pages, PageTask task, CancellationToken token, Listener listener) {
        List<Page> succeeded = new ArrayList<>();
        Map<Integer, String> errors = new LinkedHashMap<>();
        if (pages == null || task == null) {
            return new Result(succeeded, errors, false);
        }
        boolean cancelled = false;
        int total = pages.size();
        for (int position = 0; position < total; position++) {
            Page page = pages.get(position);
            if (token != null && token.isCancelled()) {
                cancelled = true;
                break;
            }
            if (page == null) {
                continue;
            }
            if (listener != null) {
                listener.onPageStarted(page, position, total);
            }
            Exception failure = null;
            try {
                task.process(page);
                succeeded.add(page);
            } catch (Exception e) {
                failure = e;
                String message = e.getMessage() == null || e.getMessage().trim().isEmpty()
                        ? e.getClass().getSimpleName() : e.getMessage();
                errors.put(page.getIndex(), message);
                // Marcamos la pagina con error sin alterar el contenido de las demas
                page.getMetadata().setState(WorkflowStage.ERROR.name());
                page.getMetadata().setNote(message);
                page.getMetadata().setTimestamp(System.currentTimeMillis());
            }
            if (listener != null) {
                listener.onPageFinished(page, position, total, failure);
            }
        }
        if (!cancelled && token != null && token.isCancelled()) {
            cancelled = true;
        }
        return new Result(succeeded, errors, cancelled);
    }
}
