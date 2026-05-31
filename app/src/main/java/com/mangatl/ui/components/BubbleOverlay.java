package com.mangatl.ui.components;

import com.mangatl.models.Bubble;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;

import java.util.function.Consumer;

/**
 * BubbleOverlay representa visualmente un globo de diálogo sobre la imagen.
 * Es un componente UI (StackPane) cuyo tamaño y posición se basan en los valores
 * del modelo Bubble. Permite editar la traducción in-place y notificar cambios
 * mediante un callback Consumer<Bubble>.
 */
public class BubbleOverlay extends StackPane {

    // Modelo de datos asociado al overlay (coordenadas, textos y flags).
    private final Bubble bubble;
    // Callback que se llama cuando el usuario edita el texto traducido del globo.
    private final Consumer<Bubble> onEdit;
    // Label que muestra el texto (translatedText o originalText si traducido es null).
    private final Label textLabel;

    /**
     * Constructor de BubbleOverlay.
     * Crea la representación visual del globo según sus coordenadas y texto.
     * @param bubble el modelo Bubble con coordenadas y textos
     * @param onEdit callback invocado cuando el usuario edita el texto del globo
     */
    public BubbleOverlay(Bubble bubble, Consumer<Bubble> onEdit) {
        // Guardamos los atributos recibidos para uso posterior.
        this.bubble = bubble;
        this.onEdit = onEdit;

        // Establecemos el tamaño del StackPane igual al del globo (width x height).
        // Usamos setPrefSize para que el layout conozca las dimensiones deseadas.
        this.setPrefSize(bubble.getWidth(), bubble.getHeight());
        this.setMaxSize(bubble.getWidth(), bubble.getHeight());

        // Posicionamos el overlay en las coordenadas x,y del Bubble dentro del contenedor padre.
        // Estas llamadas deben ejecutarse después de añadir el overlay al contenedor padre.
        this.setLayoutX(bubble.getX());
        this.setLayoutY(bubble.getY());

        // Fondo semi-transparente blanco con borde negro fino.
        BackgroundFill fill = new BackgroundFill(Color.rgb(255,255,255,0.8), new CornerRadii(4), Insets.EMPTY);
        this.setBackground(new Background(fill));
        this.setBorder(new Border(new BorderStroke(Color.BLACK, BorderStrokeStyle.SOLID, new CornerRadii(4), new BorderWidths(1))));

        // Label centrado que muestra el texto traducido o el original en gris si no existe traducción.
        textLabel = new Label();
        textLabel.setWrapText(true);
        textLabel.setAlignment(Pos.CENTER);
        textLabel.setMaxWidth(bubble.getWidth() - 8); // margen interior
        textLabel.setPadding(new Insets(4));

        // Inicializamos el texto según el estado del Bubble.
        updateLabelText();

        // Añadimos el Label al StackPane y centramos su contenido.
        this.getChildren().add(textLabel);
        StackPane.setAlignment(textLabel, Pos.CENTER);

        // Habilitamos la edición al hacer doble clic sobre el overlay (Label).
        this.setOnMouseClicked(event -> {
            // Doble clic detectado por clickCount == 2.
            if (event.getClickCount() == 2) {
                // Iniciamos la edición transformando el Label en un TextField.
                startEditing();
            }
        });
    }

    /**
     * Actualiza el contenido del Label según el translatedText u originalText.
     * Si translatedText es null se muestra originalText en gris.
     */
    private void updateLabelText() {
        // Si existe texto traducido, lo mostramos en color negro.
        if (bubble.getTranslatedText() != null && !bubble.getTranslatedText().isEmpty()) {
            textLabel.setText(bubble.getTranslatedText());
            textLabel.setTextFill(Color.BLACK);
        } else {
            // Si no hay traducción, mostramos el texto original en gris para indicar que es el OCR.
            textLabel.setText(bubble.getOriginalText() != null ? bubble.getOriginalText() : "");
            textLabel.setTextFill(Color.GRAY);
        }
    }

    /**
     * Inicia la edición del texto: reemplaza el Label por un TextField editable.
     * Al presionar Enter se guarda la edición, se marca editedByUser y se invoca el callback onEdit.
     */
    private void startEditing() {
        // Creamos un TextField con el texto actual (preferimos translatedText si existe).
        String currentText = bubble.getTranslatedText() != null ? bubble.getTranslatedText() : bubble.getOriginalText();
        TextField editor = new TextField(currentText != null ? currentText : "");
        // Ajustamos el tamaño para que ocupe el area del overlay con un pequeño padding.
        editor.setPrefWidth(bubble.getWidth() - 8);
        editor.setPrefHeight(24);

        // Reemplazamos el Label por el TextField en la UI.
        this.getChildren().clear();
        this.getChildren().add(editor);
        StackPane.setAlignment(editor, Pos.CENTER);

        // Solicitamos foco y seleccionamos todo el texto para facilitar la edición.
        editor.requestFocus();
        editor.selectAll();

        // Manejo de Enter: guardamos la edición y restauramos el Label.
        editor.setOnAction(evt -> finishEditing(editor));

        // Manejo de foco perdido: también guardamos la edición para no perder cambios.
        editor.focusedProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal) {
                // Si perdió foco, finalizamos la edición.
                finishEditing(editor);
            }
        });
    }

    /**
     * Finaliza la edición guardando el texto en el Bubble, marcando editedByUser y
     * llamando al callback onEdit. Luego restaura el Label en la UI.
     * @param editor el TextField que contiene el texto editado
     */
    private void finishEditing(TextField editor) {
        // Leemos el texto ingresado por el usuario.
        String newText = editor.getText();
        // Guardamos la nueva traducción en el modelo Bubble.
        bubble.setTranslatedText(newText);
        // Marcamos que el usuario editó manualmente la traducción.
        bubble.setEditedByUser(true);

        // Invocamos el callback para notificar la edición.
        try {
            if (onEdit != null) {
                onEdit.accept(bubble);
            }
        } catch (Exception e) {
            // Si el callback falla, no queremos que la UI quede inconsistente; registramos en consola.
            System.err.println("Error en onEdit callback: " + e.getMessage());
        }

        // Restauramos el Label con el nuevo texto.
        this.getChildren().clear();
        updateLabelText();
        this.getChildren().add(textLabel);
        StackPane.setAlignment(textLabel, Pos.CENTER);
    }
}

