package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingStatus;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.Dates;
import ifrs.computacao.biblioteca.service.ReadingService;
import ifrs.computacao.biblioteca.service.ReadingService.OpenReading;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.service.YearService;
import ifrs.computacao.biblioteca.service.YearService.YearSummary;
import ifrs.computacao.biblioteca.util.CoverView;
import ifrs.computacao.biblioteca.util.FxAsync;
import ifrs.computacao.biblioteca.util.Toast;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

/** Início: painel "Lendo agora" com o marcador do dia e o resumo do ano. */
public class WelcomeController implements NavigableController {

    private NavigationController navigationController;

    private final ReadingService readingService = ServiceFactory.createReadingService();
    private final YearService yearService = ServiceFactory.createYearService();

    @FXML private Label greetingLabel;
    @FXML private Label greetingSubtitle;
    @FXML private Label yearMiniTitle;
    @FXML private Label yearMiniValue;
    @FXML private ProgressBar yearMiniBar;
    @FXML private Label yearMiniHint;
    @FXML private Label loadingLabel;
    @FXML private VBox readingsBox;
    @FXML private VBox emptyReadings;

    private record Dashboard(List<OpenReading> readings, YearSummary year) {
    }

    @FXML
    private void initialize() {
        greetingLabel.setText(greeting());
        load();
    }

    @Override
    public void setNavigationController(NavigationController navigationController) {
        this.navigationController = navigationController;
    }

    private static String greeting() {
        int hour = LocalTime.now().getHour();
        if (hour < 5 || hour >= 18) {
            return "Boa noite, leitor";
        }
        return hour < 12 ? "Bom dia, leitor" : "Boa tarde, leitor";
    }

    // ---------------------------------------------------------------
    // CARGA
    // ---------------------------------------------------------------

    private void load() {
        FxAsync.run(() -> new Dashboard(readingService.listOpenReadings(),
                        yearService.summary(yearService.currentYear())),
                this::render,
                error -> {
                    loadingLabel.setText("Não foi possível carregar suas leituras.");
                    loadingLabel.setVisible(true);
                    loadingLabel.setManaged(true);
                });
    }

    private void render(Dashboard data) {
        loadingLabel.setVisible(false);
        loadingLabel.setManaged(false);

        renderYear(data.year());
        renderReadings(data.readings());
    }

    private void renderYear(YearSummary year) {
        yearMiniTitle.setText("MEU ANO · " + year.year());
        int done = year.completed().size();
        Double progress = year.goalProgress();

        if (progress != null) {
            yearMiniValue.setText(done + " de " + year.goal() + (year.goal() == 1 ? " livro" : " livros"));
            yearMiniBar.setProgress(progress);
            yearMiniBar.setVisible(true);
            yearMiniBar.setManaged(true);
        } else {
            yearMiniValue.setText(done + (done == 1 ? " livro concluído" : " livros concluídos"));
            yearMiniBar.setVisible(false);
            yearMiniBar.setManaged(false);
        }

        String hint = year.pagesRead() + " páginas lidas em " + year.daysRead()
                + (year.daysRead() == 1 ? " dia" : " dias");
        if (progress == null) {
            hint += " · defina uma meta em \"Meu ano\"";
        }
        yearMiniHint.setText(hint);
    }

    private void renderReadings(List<OpenReading> readings) {
        readingsBox.getChildren().clear();
        for (OpenReading open : readings) {
            readingsBox.getChildren().add(createReadingCard(open));
        }

        boolean empty = readings.isEmpty();
        emptyReadings.setVisible(empty);
        emptyReadings.setManaged(empty);

        greetingSubtitle.setText(empty
                ? "Registre onde parou e acompanhe seu ano de leitura."
                : readings.size() == 1
                        ? "Você tem 1 leitura em andamento. Onde está o marcador hoje?"
                        : "Você tem " + readings.size() + " leituras em andamento. Onde estão os marcadores hoje?");
    }

    private HBox createReadingCard(OpenReading open) {
        Reading reading = open.reading();
        Book book = reading.getBook();
        boolean paused = reading.getStatus() == ReadingStatus.PAUSED;

        CoverView cover = new CoverView(70, 104);
        cover.setTitle(book.getTitle());
        cover.setCoverSource(book.getCoverUrl());

        Label title = new Label(book.getTitle());
        title.getStyleClass().add("reading-title");
        title.setWrapText(true);

        Label author = new Label(book.getAuthors().stream()
                .map(AuthorBook::getName).sorted().collect(Collectors.joining(", ")));
        author.getStyleClass().add("reading-author");
        author.setWrapText(true);

        Integer total = book.getTotalPages();
        Double progress = reading.getProgress();
        String pageText = "Página " + reading.getCurrentPage()
                + (total != null && total > 0 ? " de " + total : "")
                + (progress != null ? "  ·  " + Math.round(progress * 100) + "%" : "");
        Label page = new Label(pageText);
        page.getStyleClass().add("reading-page");

        ProgressBar bar = new ProgressBar(progress == null ? 0 : progress);
        bar.getStyleClass().add("reading-progress");
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setVisible(progress != null);
        bar.setManaged(progress != null);

        Label meta = new Label(lastMarkText(open));
        meta.getStyleClass().add("reading-meta");

        HBox titleRow = new HBox(10, title);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        if (paused) {
            Label badge = new Label("PAUSADA");
            badge.getStyleClass().add("paused-badge");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            titleRow.getChildren().add(badge);
        }

        VBox texts = new VBox(5, titleRow, author, page, bar, meta);
        HBox.setHgrow(texts, Priority.ALWAYS);

        Button action = new Button(paused ? "Retomar leitura" : "Marcar página");
        action.getStyleClass().add("primary-button");
        action.setMinWidth(Region.USE_PREF_SIZE);
        action.setOnAction(e -> {
            e.consume();
            if (paused) {
                resume(reading);
            } else {
                ReadingDialogs.markPage(window(), book, reading, () -> {
                    load();
                    Toast.success(window(), "Marcador salvo.");
                });
            }
        });

        Button details = new Button("Ver detalhes");
        details.getStyleClass().add("link-button");
        details.setOnAction(e -> openDetails(book));

        VBox actions = new VBox(10, action, details);
        actions.setAlignment(Pos.CENTER);
        actions.setMinWidth(150);

        HBox card = new HBox(18, cover, texts, actions);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("reading-card");
        card.setOnMouseClicked(e -> {
            if (!insideButton(e.getTarget())) {
                openDetails(book);
            }
        });
        return card;
    }

    /** Cliques nos botões do card não devem abrir os detalhes. */
    private static boolean insideButton(Object target) {
        javafx.scene.Node node = target instanceof javafx.scene.Node n ? n : null;
        while (node != null) {
            if (node instanceof Button) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private static String lastMarkText(OpenReading open) {
        LocalDate last = open.lastMark();
        if (last == null) {
            return "Iniciada em " + Dates.format(open.reading().getStartDate()) + " · nenhum marcador ainda";
        }
        long days = ChronoUnit.DAYS.between(last, LocalDate.now());
        String when = days <= 0 ? "hoje" : days == 1 ? "ontem" : "há " + days + " dias";
        return "Último marcador " + when + " (" + Dates.format(last) + ")";
    }

    private void resume(Reading reading) {
        FxAsync.run(() -> {
                    readingService.resume(reading.getId());
                    return null;
                },
                ignored -> load(),
                error -> {
                    Alert alert = new Alert(Alert.AlertType.ERROR, error.getMessage());
                    alert.initOwner(window());
                    alert.setHeaderText("Não foi possível retomar a leitura");
                    alert.showAndWait();
                });
    }

    private Window window() {
        return readingsBox.getScene() == null ? null : readingsBox.getScene().getWindow();
    }

    private void openDetails(Book book) {
        navigationController.navigateTo(Page.BOOK_DETAILS, book.getId());
    }

    // ---------------------------------------------------------------
    // ATALHOS
    // ---------------------------------------------------------------

    @FXML
    private void onCreateBookClick() {
        navigationController.navigateTo(Page.BOOK_FORM);
    }

    @FXML
    private void onViewBooksClick() {
        navigationController.navigateTo(Page.BOOK_LIBRARY);
    }

    @FXML
    private void onYearClick() {
        navigationController.navigateTo(Page.YEAR);
    }
}
