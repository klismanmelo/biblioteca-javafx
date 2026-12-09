package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.Dates;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.service.YearService;
import ifrs.computacao.biblioteca.util.CoverView;
import ifrs.computacao.biblioteca.util.FxAsync;
import ifrs.computacao.biblioteca.util.Toast;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class YearController implements NavigableController {

    private static final String[] MONTHS = {"jan", "fev", "mar", "abr", "mai", "jun",
            "jul", "ago", "set", "out", "nov", "dez"};

    private NavigationController navigationController;

    private final YearService yearService = ServiceFactory.createYearService();

    private YearService.YearSummary summary;
    private boolean updatingCombo;

    @FXML
    private Label yearTitleLabel;
    @FXML
    private Label yearSubtitleLabel;
    @FXML
    private ComboBox<Integer> yearCombo;
    @FXML
    private Label goalLabel;
    @FXML
    private ProgressBar goalBar;
    @FXML
    private Label goalHint;
    @FXML
    private Button goalButton;
    @FXML
    private FlowPane statsBox;
    @FXML
    private BarChart<String, Number> pagesChart;
    @FXML
    private Label completedTitle;
    @FXML
    private FlowPane completedBox;

    @FXML
    private void initialize() {
        yearCombo.valueProperty().addListener((obs, old, year) -> {
            if (!updatingCombo && year != null) {
                loadYear(year);
            }
        });

        int current = yearService.currentYear();
        FxAsync.run(yearService::availableYears, years -> {
            updatingCombo = true;
            yearCombo.getItems().setAll(years);
            yearCombo.setValue(current);
            updatingCombo = false;
            loadYear(current);
        }, error -> yearSubtitleLabel.setText("Não foi possível carregar os seus dados."));
    }

    @Override
    public void setNavigationController(NavigationController navigationController) {
        this.navigationController = navigationController;
    }

    private void loadYear(int year) {
        yearTitleLabel.setText(String.valueOf(year));
        yearSubtitleLabel.setText("Carregando...");
        FxAsync.run(() -> yearService.summary(year), this::render,
                error -> yearSubtitleLabel.setText("Não foi possível carregar os dados de " + year + "."));
    }

    private void render(YearService.YearSummary s) {
        summary = s;
        int done = s.completed().size();

        yearSubtitleLabel.setText(done == 0
                ? "Nenhum livro concluído em " + s.year() + " ainda."
                : done + (done == 1 ? " livro concluído" : " livros concluídos") + " e "
                        + format(s.pagesRead()) + " páginas lidas em " + s.year() + ".");

        renderGoal(s);
        renderStats(s);
        renderChart(s);
        renderCompleted(s);
    }

    private void renderGoal(YearService.YearSummary s) {
        int done = s.completed().size();
        if (s.goal() == null) {
            goalLabel.setText("Sem meta definida");
            goalBar.setProgress(0);
            goalHint.setText("Defina quantos livros você quer ler em " + s.year() + " para acompanhar aqui.");
            goalButton.setText("Definir meta");
            return;
        }
        goalButton.setText("Alterar meta");
        goalLabel.setText(done + " de " + s.goal() + " livros");
        goalBar.setProgress(s.goalProgress());
        int missing = s.goal() - done;
        goalHint.setText(missing <= 0
                ? "Meta alcançada! Parabéns."
                : "Faltam " + missing + (missing == 1 ? " livro" : " livros") + " para a meta.");
    }

    private void renderStats(YearService.YearSummary s) {
        statsBox.getChildren().setAll(
                stat(String.valueOf(s.completed().size()), "livros concluídos"),
                stat(format(s.pagesRead()), "páginas lidas"),
                stat(String.valueOf(s.daysRead()), "dias com leitura"),
                stat(s.minutesRead() == 0 ? "—" : hours(s.minutesRead()), "tempo registrado"),
                stat(s.averageRating() == null ? "—"
                        : String.format(Locale.forLanguageTag("pt-BR"), "%.1f ★", s.averageRating()), "nota média"),
                stat(String.valueOf(s.inProgress()), "lendo agora"));
    }

    private VBox stat(String value, String label) {
        Label v = new Label(value);
        v.getStyleClass().add("stat-value");
        Label l = new Label(label);
        l.getStyleClass().add("stat-label");
        VBox box = new VBox(2, v, l);
        box.getStyleClass().add("stat-card");
        return box;
    }

    private void renderChart(YearService.YearSummary s) {
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (int m = 0; m < 12; m++) {
            series.getData().add(new XYChart.Data<>(MONTHS[m], s.pagesPerMonth()[m]));
        }
        pagesChart.getData().setAll(List.of(series));

        // Dica com páginas e livros ao passar o mouse
        for (int m = 0; m < 12; m++) {
            XYChart.Data<String, Number> data = series.getData().get(m);
            int books = s.booksPerMonth()[m];
            String tip = format(s.pagesPerMonth()[m]) + " páginas"
                    + (books > 0 ? " · " + books + (books == 1 ? " livro concluído" : " livros concluídos") : "");
            if (data.getNode() != null) {
                Tooltip.install(data.getNode(), new Tooltip(tip));
            }
        }
    }

    private void renderCompleted(YearService.YearSummary s) {
        completedTitle.setText("Livros concluídos em " + s.year());
        completedBox.getChildren().clear();

        if (s.completed().isEmpty()) {
            Label empty = new Label("Quando você concluir uma leitura, o livro aparece aqui.");
            empty.getStyleClass().add("muted-text");
            completedBox.getChildren().add(empty);
            return;
        }

        for (Reading r : s.completed()) {
            CoverView cover = new CoverView(64, 94);
            cover.setTitle(r.getBook().getTitle());
            cover.setCoverSource(r.getBook().getCoverUrl());

            Label title = new Label(r.getBook().getTitle());
            title.setWrapText(true);
            title.getStyleClass().add("year-book-title");

            String authors = r.getBook().getAuthors().stream()
                    .map(AuthorBook::getName).collect(Collectors.joining(", "));
            Label meta = new Label((authors.isEmpty() ? "" : authors + "\n")
                    + "Concluído em " + Dates.format(r.getEndDate())
                    + (r.getNumber() > 1 ? " · " + r.getNumber() + "ª leitura" : ""));
            meta.setWrapText(true);
            meta.getStyleClass().add("year-book-meta");

            VBox texts = new VBox(4, title, meta);
            if (r.getRating() != null) {
                Label rating = new Label("★".repeat(r.getRating()) + "☆".repeat(5 - r.getRating()));
                rating.getStyleClass().add("year-book-rating");
                texts.getChildren().add(rating);
            }

            HBox card = new HBox(12, cover, texts);
            card.setAlignment(Pos.CENTER_LEFT);
            card.getStyleClass().add("year-book");
            Long bookId = r.getBook().getId();
            card.setOnMouseClicked(e -> navigationController.navigateTo(Page.BOOK_DETAILS, bookId));
            completedBox.getChildren().add(card);
        }
    }

    @FXML
    private void onGoalClick() {
        if (summary == null) {
            return;
        }
        int year = summary.year();
        URL css = getClass().getResource("/ifrs/computacao/biblioteca/views/styles/BookDetails.css");
        FormDialog dialog = new FormDialog(yearCombo.getScene().getWindow(), "Meta do ano",
                "Quantos livros você quer ler em " + year + "?", "Salvar meta",
                css == null ? null : css.toExternalForm());
        TextField goal = dialog.add("LIVROS (deixe vazio para remover a meta)",
                FormDialog.numberField(summary.goal() == null ? "" : summary.goal().toString(), 4, "Ex: 24"));

        dialog.show(() -> {
            yearService.setGoal(year, goal.getText());
            return null;
        }, () -> {
            loadYear(year);
            Toast.success(yearCombo.getScene().getWindow(), "Meta de " + year + " salva.");
        });
    }

    private static String format(int value) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%,d", value);
    }

    private static String hours(int minutes) {
        if (minutes < 60) {
            return minutes + " min";
        }
        return (minutes / 60) + " h";
    }
}
