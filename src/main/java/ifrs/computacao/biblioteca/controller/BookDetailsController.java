package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.Note;
import ifrs.computacao.biblioteca.models.Quote;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingLog;
import ifrs.computacao.biblioteca.models.ReadingStatus;
import ifrs.computacao.biblioteca.service.Dates;
import ifrs.computacao.biblioteca.service.JournalService;
import ifrs.computacao.biblioteca.service.ReadingService;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.BookService;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.util.CoverView;
import ifrs.computacao.biblioteca.util.FxAsync;
import ifrs.computacao.biblioteca.util.Toast;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Tab;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Window;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class BookDetailsController implements NavigableController {

    private static final String NOT_INFORMED = "Não informado";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private NavigationController navigationController;

    private final BookService bookService = ServiceFactory.createBookService();
    private final ReadingService readingService = ServiceFactory.createReadingService();
    private final JournalService journalService = ServiceFactory.createJournalService();

    private Long bookId;
    private Book currentBook;

    /** Leitura em andamento (lendo ou pausada), se houver. */
    private Reading openReading;

    /** Livro e leituras carregados juntos. */
    private record Loaded(Book book, List<Reading> readings, List<Note> notes, List<Quote> quotes) {
    }

    @FXML
    private Label statusMessageLabel;
    @FXML
    private VBox contentBox;
    @FXML
    private StackPane coverContainer;
    @FXML
    private Label metaLabel;
    @FXML
    private Label titleLabel;
    @FXML
    private Label subtitleLabel;
    @FXML
    private Label authorLabel;
    @FXML
    private FlowPane tagsBox;
    @FXML
    private Label ratingLabel;
    @FXML
    private Label priorityLabel;
    @FXML
    private Label synopsisLabel;
    @FXML
    private VBox bibliographicBox;
    @FXML
    private VBox organizationBox;
    @FXML
    private Button editBookButton;
    @FXML
    private Button deleteBookButton;
    @FXML
    private Button readingActionButton;
    @FXML
    private VBox currentReadingBox;
    @FXML
    private VBox timelineBox;
    @FXML
    private VBox progressBox;
    @FXML
    private VBox diaryBox;
    @FXML
    private VBox favoriteQuoteBox;
    @FXML
    private VBox notesBox;
    @FXML
    private VBox quotesBox;
    @FXML
    private Tab notesTab;
    @FXML
    private Tab quotesTab;

    @Override
    public void setNavigationController(NavigationController navigationController) {
        this.navigationController = navigationController;
    }

    @Override
    public void onNavigate(Object data) {
        if (data instanceof Long id) {
            bookId = id;
            loadBook();
        } else {
            showMessage("Nenhum livro selecionado.");
        }
    }

    private void loadBook() {
        if (currentBook == null) {
            showMessage("Carregando livro...");
        }

        FxAsync.run(() -> {
                    Book book = bookService.findBook(bookId).orElse(null);
                    if (book == null) {
                        return new Loaded(null, List.of(), List.of(), List.of());
                    }
                    return new Loaded(book, readingService.listReadings(bookId),
                            journalService.listNotes(bookId), journalService.listQuotes(bookId));
                },
                loaded -> {
                    if (loaded.book() == null) {
                        showMessage("Esse livro não foi encontrado.");
                    } else {
                        showBook(loaded.book());
                        showReadings(loaded.readings());
                        showNotes(loaded.notes());
                        showQuotes(loaded.quotes());
                    }
                },
                error -> showMessage("Não foi possível carregar o livro."));
    }

    private void showMessage(String message) {
        statusMessageLabel.setText(message);
        statusMessageLabel.setVisible(true);
        contentBox.setVisible(false);
    }

    // ---------------------------------------------------------------
    // PREENCHER A TELA
    // ---------------------------------------------------------------

    private void showBook(Book book) {
        currentBook = book;
        CoverView cover = new CoverView(180, 260);
        cover.setTitle(book.getTitle());
        cover.setCoverSource(book.getCoverUrl());
        coverContainer.getChildren().setAll(cover);

        metaLabel.setText(buildMeta(book));
        titleLabel.setText(book.getTitle());
        setOptional(subtitleLabel, book.getSubtitle());
        authorLabel.setText(buildAuthorLine(book));
        setOptional(synopsisLabel, book.getDescription());

        // Status + tags
        tagsBox.getChildren().clear();
        Label status = new Label(book.getStatus().getLabel());
        status.getStyleClass().add("tag-status");
        tagsBox.getChildren().add(status);
        for (String tag : book.getTagList()) {
            Label label = new Label(tag);
            label.getStyleClass().add("tag-normal");
            tagsBox.getChildren().add(label);
        }

        ratingLabel.setText(stars(book.getRating()));
        priorityLabel.setText(book.getPriority() == null
                ? ""
                : "Prioridade " + book.getPriority().getLabel().toLowerCase());

        fillInfo(book);

        statusMessageLabel.setVisible(false);
        contentBox.setVisible(true);
    }

    private void fillInfo(Book book) {
        bibliographicBox.getChildren().setAll(
                infoRow("Título", book.getTitle()),
                infoRow("Subtítulo", book.getSubtitle()),
                infoRow(book.getAuthors().size() > 1 ? "Autores" : "Autor", authorNames(book)),
                infoRow("Editora", book.getPublisher()),
                infoRow("Publicação", toText(book.getPublicationYear())),
                infoRow("ISBN", book.getIsbn()),
                infoRow("Idioma", book.getLanguage()),
                infoRow("Gênero", book.getGenre()),
                infoRow("Páginas", toText(book.getTotalPages())));

        organizationBox.getChildren().setAll(
                infoRow("Status", book.getStatus().getLabel()),
                infoRow("Prioridade", book.getPriority() == null ? null : book.getPriority().getLabel()),
                infoRow("Avaliação", book.getRating() == null ? null : book.getRating() + " de 5"),
                infoRow("Tags", book.getTags()),
                infoRow("Cadastrado em", book.getCreatedAt() == null ? null : book.getCreatedAt().format(DATE)));
    }

    private HBox infoRow(String key, String value) {
        Label keyLabel = new Label(key);
        keyLabel.getStyleClass().add("info-key");

        Label valueLabel = new Label(value == null || value.isBlank() ? NOT_INFORMED : value);
        valueLabel.getStyleClass().add("info-description");
        valueLabel.setWrapText(true);

        return new HBox(10, keyLabel, valueLabel);
    }

    private String buildMeta(Book book) {
        List<String> parts = new ArrayList<>();
        if (book.getGenre() != null) {
            parts.add(book.getGenre());
        }
        if (book.getLanguage() != null) {
            parts.add(book.getLanguage());
        }
        if (book.getTotalPages() != null) {
            parts.add(book.getTotalPages() + " páginas");
        }
        return String.join(" · ", parts).toUpperCase();
    }

    private String buildAuthorLine(Book book) {
        List<String> parts = new ArrayList<>();
        String authors = authorNames(book);
        parts.add(authors == null ? "Autor desconhecido" : authors);
        if (book.getPublisher() != null) {
            parts.add(book.getPublisher());
        }
        if (book.getPublicationYear() != null) {
            parts.add(book.getPublicationYear().toString());
        }
        return String.join(" · ", parts);
    }

    private String authorNames(Book book) {
        if (book.getAuthors().isEmpty()) {
            return null;
        }
        return book.getAuthors().stream()
                .map(AuthorBook::getName)
                .collect(Collectors.joining(", "));
    }

    private String stars(Integer rating) {
        if (rating == null) {
            return "☆☆☆☆☆";
        }
        return "★".repeat(rating) + "☆".repeat(5 - rating);
    }

    private static void setOptional(Label label, String text) {
        boolean has = text != null && !text.isBlank();
        label.setText(has ? text : "");
        label.setVisible(has);
        label.setManaged(has);
    }

    private static String toText(Integer value) {
        return value == null ? null : value.toString();
    }

    // ---------------------------------------------------------------
    // DIÁRIO DE LEITURA
    // ---------------------------------------------------------------

    private void showReadings(List<Reading> readings) {
        openReading = readings.stream()
                .filter(r -> r.getStatus().isOpen())
                .findFirst()
                .orElse(null);

        readingActionButton.setText(openReading != null
                ? "Marcar página"
                : readings.isEmpty() ? "Iniciar leitura" : "Iniciar releitura");

        renderCurrentReading(readings);
        renderTimeline(readings);

        // Aba Progresso: leitura em andamento ou, se não houver, a mais recente
        Reading focus = openReading != null ? openReading : readings.stream().findFirst().orElse(null);
        renderProgress(focus);
        renderDiary(focus);
    }

    private void renderCurrentReading(List<Reading> readings) {
        currentReadingBox.getChildren().clear();

        Label title = new Label(openReading != null ? "Leitura atual" : "Sem leitura em andamento");
        title.getStyleClass().add("section-title");
        title.setWrapText(true);
        currentReadingBox.getChildren().add(title);

        if (openReading == null) {
            Label text = new Label(readings.isEmpty()
                    ? "Comece uma leitura para registrar o seu marcador de página dia a dia."
                    : "Quer ler de novo? Uma releitura começa com o marcador na página 0.");
            text.setWrapText(true);
            text.getStyleClass().add("muted-text");

            Button start = new Button(readings.isEmpty() ? "Iniciar leitura" : "Iniciar releitura");
            start.getStyleClass().add("primary-button");
            start.setOnAction(e -> openStartDialog());

            currentReadingBox.getChildren().addAll(text, start);
            return;
        }

        Reading r = openReading;

        Label badge = new Label(r.getStatus().getLabel());
        badge.getStyleClass().add("reading-badge");
        if (r.getStatus() == ReadingStatus.PAUSED) {
            badge.getStyleClass().add("paused");
        }
        Label since = new Label(r.getNumber() + "ª leitura · desde " + Dates.format(r.getStartDate()));
        since.getStyleClass().add("muted-text");
        HBox meta = new HBox(8, badge, since);
        meta.setAlignment(Pos.CENTER_LEFT);

        // Marcador: número grande + total ao lado
        Label page = new Label(String.valueOf(r.getCurrentPage()));
        page.getStyleClass().add("big-page");
        Integer total = currentBook.getTotalPages();
        Label of = new Label(total != null && total > 0 ? "de " + total + " páginas" : "páginas");
        of.getStyleClass().add("muted-text");
        HBox pageLine = new HBox(8, new Label("Página"), page, of);
        pageLine.getChildren().get(0).getStyleClass().add("muted-text");
        pageLine.setAlignment(Pos.BASELINE_LEFT);

        currentReadingBox.getChildren().addAll(meta, pageLine);

        Double progress = r.getProgress();
        if (progress != null) {
            ProgressBar bar = new ProgressBar(progress);
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.getStyleClass().add("reading-progress");
            Label percent = new Label(Math.round(progress * 100) + "% concluído");
            percent.getStyleClass().add("progress-description");
            currentReadingBox.getChildren().addAll(bar, percent);
        } else {
            Label hint = new Label("Cadastre o total de páginas do livro para ver a porcentagem.");
            hint.setWrapText(true);
            hint.getStyleClass().add("muted-text");
            currentReadingBox.getChildren().add(hint);
        }

        if (!r.getLogs().isEmpty()) {
            ReadingLog last = r.getLogs().get(r.getLogs().size() - 1);
            Label lastMark = new Label("Último marcador em " + Dates.format(last.getDate()));
            lastMark.getStyleClass().add("muted-text");
            currentReadingBox.getChildren().add(lastMark);
        }

        Button mark = new Button("Marcar página");
        mark.getStyleClass().addAll("primary-button", "small-button");
        mark.setOnAction(e -> openPageDialog());

        Button pauseResume = new Button(r.getStatus() == ReadingStatus.PAUSED ? "Retomar" : "Pausar");
        pauseResume.getStyleClass().addAll("secondary-button", "small-button");
        pauseResume.setOnAction(e -> togglePause());

        Button finish = new Button("Concluir");
        finish.getStyleClass().addAll("secondary-button", "small-button");
        finish.setOnAction(e -> openFinishDialog());

        FlowPane actions = new FlowPane(8, 8, mark, pauseResume, finish);

        Button abandon = new Button("Abandonar leitura");
        abandon.getStyleClass().add("link-button");
        abandon.setOnAction(e -> openAbandonDialog());

        currentReadingBox.getChildren().addAll(actions, abandon);
    }

    private void renderTimeline(List<Reading> readings) {
        timelineBox.getChildren().clear();

        if (readings.isEmpty()) {
            Label empty = new Label("Nenhuma leitura registrada ainda.");
            empty.getStyleClass().add("timeline-description");
            timelineBox.getChildren().add(empty);
            return;
        }

        for (Reading r : readings) {
            StringBuilder title = new StringBuilder();
            title.append(r.getNumber()).append("ª leitura · ").append(Dates.format(r.getStartDate()));
            title.append(" → ").append(r.getEndDate() == null ? "hoje" : Dates.format(r.getEndDate()));
            if (r.getRating() != null) {
                title.append(" · ").append(stars(r.getRating()));
            }

            Label heading = new Label(title.toString());
            heading.getStyleClass().add("timeline-title");

            Label status = new Label(r.getStatus().getLabel() + " · " + pageText(r));
            status.getStyleClass().add("timeline-description");

            VBox entry = new VBox(5, heading, status);
            entry.getStyleClass().add("timeline-entry");

            if (r.getReview() != null) {
                Label review = new Label("\"" + r.getReview() + "\"");
                review.setWrapText(true);
                review.getStyleClass().add("timeline-description");
                entry.getChildren().add(review);
            }

            Button delete = new Button("Excluir esta leitura");
            delete.getStyleClass().add("link-button");
            delete.setOnAction(e -> confirmDeleteReading(r));
            entry.getChildren().add(delete);

            timelineBox.getChildren().add(entry);
        }
    }

    private void renderProgress(Reading r) {
        progressBox.getChildren().clear();

        Label title = new Label("Sua jornada de leitura");
        title.getStyleClass().add("section-title");
        progressBox.getChildren().add(title);

        if (r == null) {
            Label empty = new Label("Inicie uma leitura para acompanhar o progresso.");
            empty.getStyleClass().add("muted-text");
            progressBox.getChildren().add(empty);
            return;
        }

        Label heading = new Label(r.getNumber() + "ª leitura · " + pageText(r));
        heading.getStyleClass().add("progress-heading");
        progressBox.getChildren().add(heading);

        Double progress = r.getProgress();
        if (progress != null) {
            ProgressBar bar = new ProgressBar(progress);
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.getStyleClass().add("reading-progress");
            progressBox.getChildren().add(bar);
        }

        // Estatísticas do diário
        List<ReadingLog> logs = r.getLogs();
        long days = logs.stream().map(ReadingLog::getDate).distinct().count();
        int pagesRead = logs.stream().mapToInt(l -> l.getPagesRead() == null ? 0 : l.getPagesRead()).sum();
        int minutes = logs.stream().mapToInt(l -> l.getMinutes() == null ? 0 : l.getMinutes()).sum();
        LocalDate end = r.getEndDate() != null ? r.getEndDate() : LocalDate.now();
        long totalDays = ChronoUnit.DAYS.between(r.getStartDate(), end) + 1;

        HBox stats = new HBox(10,
                stat(String.valueOf(days), days == 1 ? "dia com registro" : "dias com registro"),
                stat(days == 0 ? "—" : String.valueOf(Math.round(pagesRead / (double) days)), "páginas por dia lido"),
                stat(String.valueOf(totalDays), totalDays == 1 ? "dia desde o início" : "dias desde o início"),
                stat(minutes == 0 ? "—" : formatMinutes(minutes), "tempo registrado"));
        progressBox.getChildren().add(stats);
    }

    private VBox stat(String value, String label) {
        Label v = new Label(value);
        v.getStyleClass().add("stat-value");
        Label l = new Label(label);
        l.getStyleClass().add("stat-label");
        VBox box = new VBox(2, v, l);
        box.getStyleClass().add("stat-box");
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private void renderDiary(Reading r) {
        diaryBox.getChildren().clear();

        if (r == null || r.getLogs().isEmpty()) {
            Label empty = new Label(r == null
                    ? "Nenhum registro ainda."
                    : "Nenhum marcador registrado nesta leitura. Use \"Marcar página\" ao terminar de ler.");
            empty.setWrapText(true);
            empty.getStyleClass().add("muted-text");
            diaryBox.getChildren().add(empty);
            return;
        }

        // Mais recente primeiro
        List<ReadingLog> logs = new ArrayList<>(r.getLogs());
        Collections.reverse(logs);

        for (ReadingLog log : logs) {
            StringBuilder text = new StringBuilder();
            text.append(Dates.format(log.getDate())).append(" · página ").append(log.getPage());
            if (log.getPagesRead() != null && log.getPagesRead() > 0) {
                text.append(" · +").append(log.getPagesRead())
                        .append(log.getPagesRead() == 1 ? " página" : " páginas");
            }
            if (log.getMinutes() != null) {
                text.append(" · ").append(formatMinutes(log.getMinutes()));
            }

            Label line = new Label(text.toString());
            line.getStyleClass().add("timeline-title");

            Button delete = new Button("✕");
            delete.getStyleClass().add("delete-x");
            delete.setTooltip(new Tooltip("Apagar este registro"));
            delete.setOnAction(e -> confirmDeleteLog(log));

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox header = new HBox(8, line, spacer, delete);
            header.setAlignment(Pos.CENTER_LEFT);

            VBox entry = new VBox(4, header);
            entry.getStyleClass().add("diary-entry");

            if (log.getComment() != null) {
                Label comment = new Label(log.getComment());
                comment.setWrapText(true);
                comment.getStyleClass().add("timeline-description");
                entry.getChildren().add(comment);
            }
            diaryBox.getChildren().add(entry);
        }
    }

    private String pageText(Reading r) {
        Integer total = currentBook == null ? null : currentBook.getTotalPages();
        if (total != null && total > 0) {
            return "página " + r.getCurrentPage() + " de " + total;
        }
        return "página " + r.getCurrentPage();
    }

    private static String formatMinutes(int minutes) {
        if (minutes < 60) {
            return minutes + " min";
        }
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    // ---------------------------------------------------------------
    // ANOTAÇÕES E CITAÇÕES
    // ---------------------------------------------------------------

    private void showNotes(List<Note> notes) {
        notesTab.setText(notes.isEmpty() ? "Anotações" : "Anotações (" + notes.size() + ")");
        notesBox.getChildren().clear();

        if (notes.isEmpty()) {
            Label empty = new Label("Nenhuma anotação ainda. Registre ideias, impressões e "
                    + "trechos que fizeram você pensar.");
            empty.setWrapText(true);
            empty.getStyleClass().add("empty-hint");
            notesBox.getChildren().add(empty);
            return;
        }

        for (Note note : notes) {
            VBox card = new VBox(8);
            card.getStyleClass().add("content-card");

            if (note.getTitle() != null) {
                Label title = new Label(note.getTitle());
                title.setWrapText(true);
                title.getStyleClass().add("note-title");
                card.getChildren().add(title);
            }

            Label text = new Label(note.getText());
            text.setWrapText(true);
            text.getStyleClass().add("note-description");

            Label ref = new Label(reference(note.getPage(), note.getDate(), note.getReading()));
            ref.getStyleClass().add("note-reference");

            Button edit = new Button("Editar");
            edit.getStyleClass().add("link-button");
            edit.setOnAction(e -> openNoteDialog(note));

            Button delete = new Button("Excluir");
            delete.getStyleClass().add("link-button");
            delete.setOnAction(e -> {
                if (confirm("Excluir anotação", "Excluir esta anotação?", "Essa ação não pode ser desfeita.")) {
                    runAndReload(() -> journalService.deleteNote(note.getId()), "Anotação excluída.");
                }
            });

            card.getChildren().addAll(text, ref, new HBox(14, edit, delete));
            notesBox.getChildren().add(card);
        }
    }

    private void showQuotes(List<Quote> quotes) {
        quotesTab.setText(quotes.isEmpty() ? "Citações" : "Citações (" + quotes.size() + ")");
        quotesBox.getChildren().clear();

        // Citação favorita em destaque na aba Leituras
        Quote favorite = quotes.stream().filter(Quote::isFavorite).findFirst().orElse(null);
        favoriteQuoteBox.getChildren().clear();
        favoriteQuoteBox.setVisible(favorite != null);
        favoriteQuoteBox.setManaged(favorite != null);
        if (favorite != null) {
            Label badge = new Label("★ CITAÇÃO FAVORITA");
            badge.getStyleClass().add("quote-favorite-badge");
            Label text = new Label("“" + favorite.getText() + "”");
            text.setWrapText(true);
            text.getStyleClass().add("favorite-quote");
            Label ref = new Label(reference(favorite.getPage(), favorite.getDate(), null));
            ref.getStyleClass().add("quote-reference");
            favoriteQuoteBox.getChildren().addAll(badge, text, ref);
        }

        if (quotes.isEmpty()) {
            Label empty = new Label("Nenhuma citação ainda. Guarde aqui as frases que você quer lembrar.");
            empty.setWrapText(true);
            empty.getStyleClass().add("empty-hint");
            quotesBox.getChildren().add(empty);
            return;
        }

        for (Quote quote : quotes) {
            VBox card = new VBox(10);
            card.getStyleClass().add("quote-card");

            if (quote.isFavorite()) {
                Label badge = new Label("★ FAVORITA");
                badge.getStyleClass().add("quote-favorite-badge");
                card.getChildren().add(badge);
            }

            Label text = new Label("“" + quote.getText() + "”");
            text.setWrapText(true);
            text.getStyleClass().add("favorite-quote");

            Label ref = new Label(reference(quote.getPage(), quote.getDate(), quote.getReading()));
            ref.getStyleClass().add("quote-reference");

            Button fav = new Button(quote.isFavorite() ? "☆ Desmarcar favorita" : "★ Favoritar");
            fav.getStyleClass().add("quote-action");
            fav.setOnAction(e -> runAndReload(() -> journalService.toggleFavorite(quote.getId()),
                    quote.isFavorite() ? "Citação desmarcada como favorita." : "Citação marcada como favorita."));

            Button edit = new Button("Editar");
            edit.getStyleClass().add("quote-action");
            edit.setOnAction(e -> openQuoteDialog(quote));

            Button delete = new Button("Excluir");
            delete.getStyleClass().add("quote-action");
            delete.setOnAction(e -> {
                if (confirm("Excluir citação", "Excluir esta citação?", "Essa ação não pode ser desfeita.")) {
                    runAndReload(() -> journalService.deleteQuote(quote.getId()), "Citação excluída.");
                }
            });

            card.getChildren().addAll(text, ref, new HBox(12, fav, edit, delete));
            quotesBox.getChildren().add(card);
        }
    }

    /** "Página 45 · 12/06/2026 · 1ª leitura" (partes ausentes são omitidas). */
    private String reference(Integer page, LocalDate date, Reading reading) {
        List<String> parts = new ArrayList<>();
        if (page != null) {
            parts.add("Página " + page);
        }
        parts.add(Dates.format(date));
        if (reading != null) {
            parts.add(reading.getNumber() + "ª leitura");
        }
        return String.join(" · ", parts);
    }

    @FXML
    private void onNewNote() {
        openNoteDialog(null);
    }

    @FXML
    private void onNewQuote() {
        openQuoteDialog(null);
    }

    private String defaultPage() {
        return openReading != null && openReading.getCurrentPage() > 0
                ? String.valueOf(openReading.getCurrentPage())
                : "";
    }

    private void openNoteDialog(Note note) {
        FormDialog dialog = new FormDialog(window(), note == null ? "Nova anotação" : "Editar anotação",
                note == null ? "Nova anotação" : "Editar anotação",
                "Salvar", ReadingDialogs.css());
        TextField page = dialog.add("PÁGINA (opcional)", FormDialog.numberField(
                note == null ? defaultPage() : note.getPage() == null ? "" : note.getPage().toString(), 5, "Ex: 45"));
        TextField title = dialog.add("TÍTULO (opcional)", new TextField(note == null || note.getTitle() == null ? "" : note.getTitle()));
        title.setTextFormatter(new TextFormatter<>(c -> c.getControlNewText().length() <= Note.MAX_TITLE ? c : null));
        TextArea text = dialog.add("ANOTAÇÃO", FormDialog.textArea("O que você pensou?", Note.MAX_TEXT));
        text.setPrefRowCount(6);
        if (note != null) {
            text.setText(note.getText());
        }

        Long noteId = note == null ? null : note.getId();
        dialog.show(() -> journalService.saveNote(noteId, bookId, page.getText(), title.getText(), text.getText()),
                reloadWith(noteId == null ? "Anotação adicionada." : "Anotação atualizada."));
    }

    private void openQuoteDialog(Quote quote) {
        FormDialog dialog = new FormDialog(window(), quote == null ? "Nova citação" : "Editar citação",
                quote == null ? "Nova citação" : "Editar citação",
                "Salvar", ReadingDialogs.css());
        TextField page = dialog.add("PÁGINA (opcional)", FormDialog.numberField(
                quote == null ? defaultPage() : quote.getPage() == null ? "" : quote.getPage().toString(), 5, "Ex: 112"));
        TextArea text = dialog.add("CITAÇÃO", FormDialog.textArea("Copie o trecho do livro", Quote.MAX_TEXT));
        text.setPrefRowCount(5);
        CheckBox favorite = new CheckBox("Marcar como citação favorita do livro");
        dialog.add("", favorite);
        if (quote != null) {
            text.setText(quote.getText());
            favorite.setSelected(quote.isFavorite());
        }

        Long quoteId = quote == null ? null : quote.getId();
        dialog.show(() -> journalService.saveQuote(quoteId, bookId, page.getText(), text.getText(),
                favorite.isSelected()), reloadWith(quoteId == null ? "Citação adicionada." : "Citação atualizada."));
    }

    private void runAndReload(Runnable action, String successMessage) {
        FxAsync.run(() -> {
            action.run();
            return null;
        }, ignored -> reloadWith(successMessage).run(), this::showError);
    }

    /** Recarrega a tela e mostra um aviso de sucesso. */
    private Runnable reloadWith(String successMessage) {
        return () -> {
            loadBook();
            Toast.success(window(), successMessage);
        };
    }

    // ---------------------------------------------------------------
    // AÇÕES DO DIÁRIO
    // ---------------------------------------------------------------

    @FXML
    private void onReadingActionClick() {
        if (openReading != null) {
            openPageDialog();
        } else {
            openStartDialog();
        }
    }

    private Window window() {
        return contentBox.getScene().getWindow();
    }

    private void openStartDialog() {
        ReadingDialogs.start(window(), currentBook, reloadWith("Leitura iniciada. Boa leitura!"));
    }

    private void openPageDialog() {
        ReadingDialogs.markPage(window(), currentBook, openReading, reloadWith("Marcador salvo."));
    }

    private void togglePause() {
        Reading r = openReading;
        boolean paused = r.getStatus() == ReadingStatus.PAUSED;
        FxAsync.run(() -> {
            if (paused) {
                readingService.resume(r.getId());
            } else {
                readingService.pause(r.getId());
            }
            return null;
        }, ignored -> reloadWith(paused ? "Leitura retomada." : "Leitura pausada.").run(), this::showError);
    }

    private void openFinishDialog() {
        if (openReading != null) {
            ReadingDialogs.finish(window(), openReading, reloadWith("Leitura concluída. Parabéns!"));
        }
    }

    private void openAbandonDialog() {
        ReadingDialogs.abandon(window(), openReading, reloadWith("Leitura encerrada."));
    }

    private void confirmDeleteLog(ReadingLog log) {
        if (confirm("Apagar registro", "Apagar o marcador de " + Dates.format(log.getDate())
                + " (página " + log.getPage() + ")?", "O marcador atual será recalculado.")) {
            FxAsync.run(() -> {
                readingService.deleteLog(log.getId());
                return null;
            }, ignored -> reloadWith("Registro apagado.").run(), this::showError);
        }
    }

    private void confirmDeleteReading(Reading r) {
        if (confirm("Excluir leitura", "Excluir a " + r.getNumber() + "ª leitura?",
                "Os registros do diário desta leitura também serão apagados. "
                        + "Essa ação não pode ser desfeita.")) {
            FxAsync.run(() -> {
                readingService.deleteReading(r.getId());
                return null;
            }, ignored -> reloadWith("Leitura excluída.").run(), this::showError);
        }
    }

    private boolean confirm(String title, String header, String content) {
        return ReadingDialogs.confirm(window(), title, header, content);
    }

    private void showError(Throwable error) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(window());
        alert.setTitle("Algo deu errado");
        alert.setHeaderText(null);
        alert.setContentText(error instanceof IllegalArgumentException
                ? error.getMessage()
                : "Não foi possível concluir a ação. Tente novamente.");
        alert.showAndWait();
        loadBook();
    }

    // ---------------------------------------------------------------
    // AÇÕES
    // ---------------------------------------------------------------

    @FXML
    private void onEditClick() {
        if (bookId != null) {
            navigationController.navigateTo(Page.BOOK_FORM, bookId);
        }
    }

    @FXML
    private void onDeleteClick() {
        if (bookId == null) {
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Excluir livro");
        confirm.setHeaderText("Excluir \"" + titleLabel.getText() + "\"?");
        confirm.setContentText("O livro e a capa dele serão removidos da biblioteca. "
                + "Essa ação não pode ser desfeita.");

        ButtonType delete = new ButtonType("Excluir", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        confirm.getButtonTypes().setAll(cancel, delete);

        if (confirm.showAndWait().orElse(cancel) != delete) {
            return;
        }

        editBookButton.setDisable(true);
        deleteBookButton.setDisable(true);

        FxAsync.run(() -> {
            bookService.deleteBook(bookId);
            return null;
        }, ignored -> {
            Window owner = window();
            navigationController.navigateTo(Page.BOOK_LIBRARY);
            Toast.success(owner, "Livro excluído da biblioteca.");
        }, error -> {
            editBookButton.setDisable(false);
            deleteBookButton.setDisable(false);
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Erro ao excluir");
            alert.setHeaderText(null);
            alert.setContentText("Não foi possível excluir o livro. Tente novamente.");
            alert.showAndWait();
        });
    }

    @FXML
    private void onBackClick() {
        navigationController.navigateTo(Page.BOOK_LIBRARY);
    }
}
