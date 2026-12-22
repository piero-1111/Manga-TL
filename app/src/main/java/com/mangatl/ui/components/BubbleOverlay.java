package com.mangatl.ui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.geometry.Insets;
import javafx.scene.paint.Color;
import com.mangatl.models.Bubble;

import java.util.function.Consumer;

/**
 * BubbleOverlay representa visualmente un globo de dialogo sobre la imagen.
 * Es un componente UI (StackPane) cuyo tamano y posicion se basan en los valores
 * del modelo Bubble. Permite editar la traduccion in-place y notificar cambios
 * mediante un callback Consumer<Bubble>.
 */
public class BubbleOverlay extends StackPane {

    // Modelo de datos asociado al overlay (coordenadas, textos y flags)
    private final Bubble bubble;
    // Callback que se llama cuando el usuario edita el texto traducido del globo
    private final Consumer<Bubble> onEdit;
    // Label que muestra el texto (translatedText o originalText si traducido es null)
    private final Label textLabel;
    // Indica si el overlay esta en modo edicion para evitar finalizar dos veces
    private boolean editing;
    // true cuando la imagen de fondo ya muestra el render final y solo se necesita un area clicable
    private final boolean hitAreaOnly;

    /**
     * Constructor de BubbleOverlay.
     * Crea la representacion visual del globo segun sus coordenadas y texto.
     * @param bubble el modelo Bubble con coordenadas y textos
     * @param onEdit callback invocado cuando el usuario edita el texto del globo
     */
    public BubbleOverlay(Bubble bubble, Consumer<Bubble> onEdit) {
        // Por defecto el overlay dibuja su propio texto sobre la imagen
        this(bubble, onEdit, false);
    }

    /**
     * Constructor de BubbleOverlay con modo de area clicable.
     * En modo hitAreaOnly no se pinta ninguna caja: la imagen de fondo ya es el
     * render final y el overlay solo captura el doble clic para editar.
     * @param bubble el modelo Bubble con coordenadas y textos
     * @param onEdit callback invocado cuando el usuario edita el texto del globo
     * @param hitAreaOnly true para mostrar solo un area transparente clicable
     */
    public BubbleOverlay(Bubble bubble, Consumer<Bubble> onEdit, boolean hitAreaOnly) {
        // Guardamos los atributos recibidos para uso posterior
        this.bubble = bubble;
        this.onEdit = onEdit;
        this.editing = false;
        this.hitAreaOnly = hitAreaOnly;

        // Posicionamos el overlay en las coordenadas x,y del Bubble dentro del Pane padre
        this.setLayoutX(Math.max(0, bubble.getX()));
        this.setLayoutY(Math.max(0, bubble.getY()));
        // Fijamos el tamano preferido al del globo
        this.setPrefSize(Math.max(8, bubble.getWidth()), Math.max(8, bubble.getHeight()));
        this.setMinSize(Math.max(8, bubble.getWidth()), Math.max(8, bubble.getHeight()));
        this.setMaxSize(Math.max(8, bubble.getWidth()), Math.max(8, bubble.getHeight()));

        // Fondo blanco, borde de acento y efecto hover definidos en el tema global;
        // en modo hitAreaOnly la caja es transparente para mostrar el render real
        this.getStyleClass().add(hitAreaOnly ? "bubble-hit-area" : "bubble-overlay");
        // Pista visual para indicar que el globo se puede editar con doble clic
        Tooltip.install(this, new Tooltip("Double-click to edit the translation"));

        // Label centrado que muestra el texto traducido o el original en gris si no existe traduccion
        textLabel = new Label();
        textLabel.setWrapText(true);
        textLabel.setAlignment(Pos.CENTER);
        textLabel.setMaxWidth(Math.max(8, bubble.getWidth() - 8));
        textLabel.setPadding(new Insets(4));
        if (hitAreaOnly) {
            // El texto ya esta pintado en la imagen renderizada
            textLabel.setOpacity(0);
        }

        // Inicializamos el texto segun el estado del Bubble
        updateLabelText();

        // Anadimos el Label al StackPane y centramos su contenido
        this.getChildren().add(textLabel);
        StackPane.setAlignment(textLabel, Pos.CENTER);

        // Habilitamos la edicion al hacer doble clic sobre el overlay
        this.setOnMouseClicked(event -> {
            // Doble clic detectado por clickCount == 2
            if (event.getClickCount() == 2) {
                startEditing();
            }
        });
    }

    /**
     * Devuelve el modelo Bubble asociado a este overlay.
     * @return globo representado por el overlay
     */
    public Bubble getBubble() {
        // Se expone para que el panel pueda refrescar el overlay tras editar el texto
        return bubble;
    }

    /**
     * Refresca el texto mostrado si el overlay no esta en modo edicion.
     */
    public void refreshText() {
        // Evitamos pisar el TextField mientras el usuario esta escribiendo
        if (!editing) {
            updateLabelText();
        }
    }

    /**
     * Actualiza el contenido del Label segun el translatedText u originalText.
     * Si translatedText es null o vacio se muestra originalText en gris.
     */
    private void updateLabelText() {
        // En modo hitAreaOnly el label permanece invisible salvo mientras se edita
        if (hitAreaOnly) {
            textLabel.setOpacity(0);
            return;
        }
        // Si existe texto traducido, lo mostramos en color negro
        if (bubble.getTranslatedText() != null && !bubble.getTranslatedText().isEmpty()) {
            textLabel.setText(bubble.getTranslatedText());
            textLabel.setTextFill(Color.BLACK);
        } else {
            // Si no hay traduccion, mostramos el texto original en gris para indicar que es el OCR
            textLabel.setText(bubble.getOriginalText() != null ? bubble.getOriginalText() : "");
            textLabel.setTextFill(Color.GRAY);
        }
    }

    /**
     * Inicia la edicion del texto: reemplaza el Label por un TextField editable.
     * Al presionar Enter o perder el foco se guarda la edicion.
     */
    private void startEditing() {
        // Evitamos iniciar una segunda edicion si ya estamos editando
        if (editing) {
            return;
        }
        editing = true;

        // Creamos un TextField con el texto actual (preferimos translatedText si existe)
        String currentText = bubble.getTranslatedText() != null ? bubble.getTranslatedText() : bubble.getOriginalText();
        TextField editor = new TextField(currentText != null ? currentText : "");
        // Ajustamos el tamano para que ocupe el area del overlay
        editor.setPrefWidth(Math.max(8, bubble.getWidth() - 8));
        editor.setPrefHeight(24);
        // En modo hitAreaOnly ocultamos la imagen de fondo no debe impedir ver el campo
        if (hitAreaOnly) {
            editor.setStyle("-fx-background-color: white; -fx-text-fill: black;");
        }

        // Reemplazamos el Label por el TextField en la UI
        this.getChildren().clear();
        this.getChildren().add(editor);
        StackPane.setAlignment(editor, Pos.CENTER);

        // Solicitamos foco y seleccionamos todo el texto para facilitar la edicion
        editor.requestFocus();
        editor.selectAll();

        // Enter guarda la edicion y restaura el Label
        editor.setOnAction(evt -> finishEditing(editor));

        // Perdida de foco tambien guarda la edicion para no perder cambios
        editor.focusedProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal) {
                finishEditing(editor);
            }
        });
    }

    /**
     * Finaliza la edicion guardando el texto en el Bubble, marcando editedByUser y
     * llamando al callback onEdit. Luego restaura el Label en la UI.
     * @param editor el TextField que contiene el texto editado
     */
    private void finishEditing(TextField editor) {
        // Evitamos ejecutar el cierre dos veces (Enter + perdida de foco)
        if (!editing) {
            return;
        }
        editing = false;

        // Leemos el texto ingresado por el usuario
        String newText = editor.getText();
        // Guardamos la nueva traduccion en el modelo Bubble
        bubble.setTranslatedText(newText);
        // Marcamos que el usuario edito manualmente la traduccion
        bubble.setEditedByUser(true);

        // Notificamos la edicion al callback
        if (onEdit != null) {
            try {
                onEdit.accept(bubble);
            } catch (Exception e) {
                // Si el callback falla, registramos el error y mantenemos la UI consistente
                org.slf4j.LoggerFactory.getLogger(BubbleOverlay.class)
                        .error("Error en callback onEdit del globo {}: {}", bubble.getId(), e.getMessage(), e);
            }
        }

        // Restauramos el Label con el nuevo texto
        updateLabelText();
        this.getChildren().clear();
        this.getChildren().add(textLabel);
        StackPane.setAlignment(textLabel, Pos.CENTER);
    }
}
