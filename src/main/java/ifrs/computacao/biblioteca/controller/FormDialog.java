package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.service.Dates;
import ifrs.computacao.biblioteca.service.ValidationException;
import ifrs.computacao.biblioteca.util.FxAsync;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.concurrent.Callable;

/**
 * Diálogo de formulário simples usado pelo diário de leitura. A ação de
 * salvar roda fora da thread da interface; se der erro de validação, as
 * mensagens aparecem no próprio diálogo, que continua aberto.
 */
class FormDialog {

    private final Dialog<Void> dialog = new Dialog<>();
    private final GridPane grid = new GridPane();
    private final Label errorLabel = new Label();
    private final ButtonType okType;
    private int row = 0;

    FormDialog(Window owner, String title, String header, String okText, String stylesheet) {
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(title);
        dialog.setHeaderText(header);

        okType = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(
                new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE), okType);
        dialog.getDialogPane().getStyleClass().add("reading-dialog");
        if (stylesheet != null) {
            dialog.getDialogPane().getStylesheets().add(stylesheet);
        }

        grid.setHgap(12);
        grid.setVgap(6);

        errorLabel.getStyleClass().add("dialog-error");
        errorLabel.setWrapText(true);
        errorLabel.setMaxWidth(380);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        VBox content = new VBox(12, errorLabel, grid);
        content.setPrefWidth(400);
        dialog.getDialogPane().setContent(content);
    }

    /** Campo com rótulo em cima; ocupa a linha inteira. */
    <T extends Node> T add(String label, T field) {
        Label l = new Label(label);
        l.getStyleClass().add("dialog-label");
        grid.add(l, 0, row++);
        grid.add(field, 0, row++);
        if (field instanceof javafx.scene.layout.Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        GridPane.setFillWidth(field, true);
        return field;
    }

    void addText(String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMaxWidth(380);
        l.getStyleClass().add("muted-text");
        grid.add(l, 0, row++);
    }

    /** Mostra o diálogo; {@code action} roda ao confirmar. */
    void show(Callable<?> action, Runnable onSuccess) {
        Button ok = (Button) dialog.getDialogPane().lookupButton(okType);
        ok.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume(); // não fecha até salvar
            ok.setDisable(true);
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);

            FxAsync.run(action, result -> {
                dialog.close();
                onSuccess.run();
            }, error -> {
                ok.setDisable(false);
                String message;
                if (error instanceof ValidationException v) {
                    message = "• " + String.join("\n• ", v.getErrors().values());
                } else if (error instanceof IllegalArgumentException) {
                    message = error.getMessage();
                } else {
                    message = "Não foi possível salvar. Tente novamente.";
                }
                errorLabel.setText(message);
                errorLabel.setVisible(true);
                errorLabel.setManaged(true);
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
            });
        });
        dialog.show();
    }

    // ---------------------------------------------------------------
    // CAMPOS PRONTOS
    // ---------------------------------------------------------------

    /** Seletor de data no formato dd/MM/aaaa, sem datas futuras. */
    static DatePicker datePicker(LocalDate value) {
        DatePicker picker = new DatePicker(value);
        picker.setPromptText("dd/mm/aaaa");
        picker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return Dates.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                try {
                    return LocalDate.parse(text.trim(), Dates.BR);
                } catch (DateTimeParseException e) {
                    return null;
                }
            }
        });
        picker.setDayCellFactory(p -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date.isAfter(LocalDate.now()));
            }
        });
        return picker;
    }

    /** Lê a data digitada mesmo que o usuário não tenha apertado Enter. */
    static LocalDate dateOf(DatePicker picker) {
        String text = picker.getEditor().getText();
        return picker.getConverter().fromString(text);
    }

    static TextField numberField(String value, int maxDigits, String prompt) {
        TextField field = new TextField(value);
        field.setPromptText(prompt);
        String regex = "\\d{0," + maxDigits + "}";
        field.setTextFormatter(new TextFormatter<>(c -> c.getControlNewText().matches(regex) ? c : null));
        return field;
    }

    static TextArea textArea(String prompt, int maxLength) {
        TextArea area = new TextArea();
        area.setPromptText(prompt);
        area.setWrapText(true);
        area.setPrefRowCount(3);
        area.setTextFormatter(new TextFormatter<>(c -> c.getControlNewText().length() <= maxLength ? c : null));
        return area;
    }
}
