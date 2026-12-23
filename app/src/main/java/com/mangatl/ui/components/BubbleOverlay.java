package com.mangatl.ui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.geometry.Insets;
import javafx.scene.paint.Color;
import com.mangatl.models.Bubble;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * BubbleOverlay representa visualmente un globo de dialogo sobre la imagen.
 * Permite editar la traduccion in-place y, si se inyecta un manejador de
 * confirmacion, delega el cambio en el sistema de comandos para permitir undo/redo.
 */
public class BubbleOverlay extends StackPane {

    // Modelo de datos asociado al overlay (coordenadas, textos y flags)
    private final Bubble bubble;
    // Callback legado que se llama cuando el usuario edita el texto traducido
    private final Consumer<Bubble> onEdit;
    // Manejador opcional (bubble, nuevoTexto) que aplica la edicion via comandos
    private final BiConsumer<Bubble, String> onTextCommit;
    // Label que muestra el texto traducido o el original en gris
    private final Label textLabel;
    // Indica si el overlay esta en modo edicion para evitar finalizar dos veces
    private boolean editing;
    // true cuando la imagen de fondo ya muestra el render final
    private final boolean hitAreaOnly;

    /**
     * Constructor de BubbleOverlay.
     * @param bubble el modelo Bubble con coordenadas y textos
     * @param onEdit callback invocado cuando el usuario edita el texto del globo
     */
    public BubbleOverlay(Bubble bubble, Consumer<Bubble> onEdit) {
        this(bubble, onEdit, false, null);
    }

    /**
     * Constructor de BubbleOverlay con modo de area clicable.
     * @param bubble el modelo Bubble con coordenadas y textos
     * @param onEdit callback invocado cuando el usuario edita el texto del globo
     * @param hitAreaOnly true para mostrar solo un area transparente clicable
     */
    public BubbleOverlay(Bubble bubble, Consumer<Bubble> onEdit, boolean hitAreaOnly) {
        this(bubble, onEdit, hitAreaOnly, null);
    }

    /**
     * Constructor completo con delegacion de edicion de texto.
     * @param bubble modelo del globo
     * @param onEdit callback legado de edicion
     * @param hitAreaOnly true para area clicable transparente
     * @param onTextCommit manejador opcional (bubble, nuevoTexto) para aplicar comandos
     */
    public BubbleOverlay(Bubble bubble, Consumer<Bubble> onEdit, boolean hitAreaOnly,
                         BiConsumer<Bubble, String> onTextCommit) {
        this.bubble = bubble;
        this.onEdit = onEdit;
        this.editing = false;
        this.hitAreaOnly = hitAreaOnly;
        this.onTextCommit = onTextCommit;

        this.getStyleClass().add(hitAreaOnly ? "bubble-hit-area" : "bubble-overlay");
        Tooltip.install(this, new Tooltip("Double-click to edit the translation"));

        textLabel = new Label();
        textLabel.setWrapText(true);
        textLabel.setAlignment(Pos.CENTER);
        textLabel.setMaxWidth(Math.max(8, bubble.getWidth() - 8));
        textLabel.setPadding(new Insets(4));
        if (hitAreaOnly) {
            textLabel.setOpacity(0);
        }
        updateLabelText();
        this.getChildren().add(textLabel);
        StackPane.setAlignment(textLabel, Pos.CENTER);
        syncGeometry();

        this.setOnMouseClicked(event -> {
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
        return bubble;
    }

    /**
     * Actualiza posicion, tamano y ancho maximo del label desde el modelo.
     */
    public void syncGeometry() {
        int width = Math.max(8, bubble.getWidth());
        int height = Math.max(8, bubble.getHeight());
        this.setLayoutX(Math.max(0, bubble.getX()));
        this.setLayoutY(Math.max(0, bubble.getY()));
        this.setPrefSize(width, height);
        this.setMinSize(width, height);
        this.setMaxSize(width, height);
        if (textLabel != null) {
            textLabel.setMaxWidth(Math.max(8, width - 8));
        }
    }

    /**
     * Refresca el texto mostrado si el overlay no esta en modo edicion.
     */
    public void refreshText() {
        if (!editing) {
            updateLabelText();
        }
    }

    /**
     * Actualiza el contenido del Label segun translatedText u originalText.
     */
    private void updateLabelText() {
        if (hitAreaOnly) {
            textLabel.setOpacity(0);
            return;
        }
        if (bubble.getTranslatedText() != null && !bubble.getTranslatedText().isEmpty()) {
            textLabel.setText(bubble.getTranslatedText());
            textLabel.setTextFill(Color.BLACK);
        } else {
            textLabel.setText(bubble.getOriginalText() != null ? bubble.getOriginalText() : "");
            textLabel.setTextFill(Color.GRAY);
        }
    }

    /**
     * Inicia la edicion del texto con un TextField.
     */
    private void startEditing() {
        if (editing) {
            return;
        }
        editing = true;
        String currentText = bubble.getTranslatedText() != null ? bubble.getTranslatedText() : bubble.getOriginalText();
        TextField editor = new TextField(currentText != null ? currentText : "");
        editor.setPrefWidth(Math.max(8, bubble.getWidth() - 8));
        editor.setPrefHeight(24);
        if (hitAreaOnly) {
            editor.setStyle("-fx-background-color: white; -fx-text-fill: black;");
        }
        this.getChildren().clear();
        this.getChildren().add(editor);
        StackPane.setAlignment(editor, Pos.CENTER);
        editor.requestFocus();
        editor.selectAll();
        editor.setOnAction(evt -> finishEditing(editor));
        editor.focusedProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal) {
                finishEditing(editor);
            }
        });
    }

    /**
     * Finaliza la edicion delegando en el manejador de comandos o aplicando directo.
     * @param editor campo de texto editado
     */
    private void finishEditing(TextField editor) {
        if (!editing) {
            return;
        }
        editing = false;
        String newText = editor.getText();
        if (onTextCommit != null) {
            try {
                onTextCommit.accept(bubble, newText);
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(BubbleOverlay.class)
                        .error("Error en manejador de edicion del globo {}: {}", bubble.getId(), e.getMessage(), e);
            }
        } else {
            bubble.setTranslatedText(newText);
            bubble.setEditedByUser(true);
            if (onEdit != null) {
                try {
                    onEdit.accept(bubble);
                } catch (Exception e) {
                    org.slf4j.LoggerFactory.getLogger(BubbleOverlay.class)
                            .error("Error en callback onEdit del globo {}: {}", bubble.getId(), e.getMessage(), e);
                }
            }
        }
        updateLabelText();
        this.getChildren().clear();
        this.getChildren().add(textLabel);
        StackPane.setAlignment(textLabel, Pos.CENTER);
    }
}
