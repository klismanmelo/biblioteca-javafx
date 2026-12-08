package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingLog;
import ifrs.computacao.biblioteca.service.ReadingService;
import ifrs.computacao.biblioteca.service.ServiceFactory;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Window;

import java.net.URL;
import java.time.LocalDate;

/**
 * Diálogos do diário de leitura (iniciar, marcar página, concluir,
 * abandonar). Usados na tela do livro e no painel "Lendo agora".
 */
final class ReadingDialogs {

    private static final ReadingService SERVICE = ServiceFactory.createReadingService();

    private ReadingDialogs() {
    }

    static String css() {
        URL css = ReadingDialogs.class.getResource("/ifrs/computacao/biblioteca/views/styles/BookDetails.css");
        return css == null ? null : css.toExternalForm();
    }

    static void start(Window owner, Book book, Runnable after) {
        FormDialog dialog = new FormDialog(owner, "Iniciar leitura",
                "Iniciar leitura de \"" + book.getTitle() + "\"", "Iniciar", css());
        DatePicker start = dialog.add("DATA DE INÍCIO", FormDialog.datePicker(LocalDate.now()));

        dialog.show(() -> SERVICE.startReading(book.getId(), FormDialog.dateOf(start)), after);
    }

    /** Marca a página; ao chegar na última, oferece concluir a leitura. */
    static void markPage(Window owner, Book book, Reading reading, Runnable after) {
        Integer total = book.getTotalPages();

        FormDialog dialog = new FormDialog(owner, "Marcar página",
                "Onde está o seu marcador em \"" + book.getTitle() + "\"?", "Salvar marcador", css());
        DatePicker date = dialog.add("DATA", FormDialog.datePicker(LocalDate.now()));
        TextField page = dialog.add(total != null && total > 0 ? "PÁGINA (de " + total + ")" : "PÁGINA",
                FormDialog.numberField(String.valueOf(reading.getCurrentPage()), 5, "Ex: 120"));
        TextField minutes = dialog.add("MINUTOS LENDO (opcional)", FormDialog.numberField("", 4, "Ex: 30"));
        TextArea comment = dialog.add("COMENTÁRIO DO DIA (opcional)",
                FormDialog.textArea("Como foi a leitura hoje?", ReadingLog.MAX_COMMENT));

        final boolean[] reachedEnd = {false};
        dialog.show(() -> {
            ReadingService.PageResult result = SERVICE.registerPage(reading.getId(),
                    FormDialog.dateOf(date), page.getText(), minutes.getText(), comment.getText());
            reachedEnd[0] = result.reachedLastPage();
            return result;
        }, () -> {
            after.run();
            if (reachedEnd[0] && askToFinish(owner)) {
                finish(owner, reading, after);
            }
        });
    }

    private static boolean askToFinish(Window owner) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.initOwner(owner);
        alert.setTitle("Última página");
        alert.setHeaderText("Você chegou à última página!");
        alert.setContentText("Quer concluir esta leitura agora?");
        ButtonType yes = new ButtonType("Concluir leitura", ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType("Agora não", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(no, yes);
        return alert.showAndWait().orElse(no) == yes;
    }

    static void finish(Window owner, Reading reading, Runnable after) {
        FormDialog dialog = new FormDialog(owner, "Concluir leitura",
                "Concluir a " + reading.getNumber() + "ª leitura", "Concluir", css());
        DatePicker end = dialog.add("DATA DE CONCLUSÃO", FormDialog.datePicker(LocalDate.now()));
        ComboBox<String> rating = dialog.add("AVALIAÇÃO DESTA LEITURA", new ComboBox<>());
        rating.getItems().setAll("Sem avaliação", "★", "★★", "★★★", "★★★★", "★★★★★");
        rating.getSelectionModel().select(0);
        TextArea review = dialog.add("O QUE ACHOU? (opcional)",
                FormDialog.textArea("Uma frase sobre esta leitura", Reading.MAX_REVIEW));

        dialog.show(() -> {
            int index = rating.getSelectionModel().getSelectedIndex();
            SERVICE.finish(reading.getId(), FormDialog.dateOf(end), index <= 0 ? null : index,
                    review.getText());
            return null;
        }, after);
    }

    static void abandon(Window owner, Reading reading, Runnable after) {
        FormDialog dialog = new FormDialog(owner, "Abandonar leitura",
                "Abandonar a " + reading.getNumber() + "ª leitura?", "Abandonar", css());
        dialog.addText("O marcador fica na página " + reading.getCurrentPage()
                + ". Depois você pode começar uma nova leitura deste livro.");
        DatePicker end = dialog.add("DATA", FormDialog.datePicker(LocalDate.now()));
        TextArea reason = dialog.add("MOTIVO (opcional)",
                FormDialog.textArea("Por que parou?", Reading.MAX_REVIEW));

        dialog.show(() -> {
            SERVICE.abandon(reading.getId(), FormDialog.dateOf(end), reason.getText());
            return null;
        }, after);
    }

    /** Confirmação simples (Confirmar / Cancelar). */
    static boolean confirm(Window owner, String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        ButtonType ok = new ButtonType("Confirmar", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(cancel, ok);
        return alert.showAndWait().orElse(cancel) == ok;
    }
}
