package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.BookService;
import ifrs.computacao.biblioteca.service.ReadingService;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.util.CoverView;
import ifrs.computacao.biblioteca.util.FxAsync;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class LibraryController implements NavigableController {

    private static final String ALL = "Todos";

    private NavigationController navigationController;

    private final BookService bookService = ServiceFactory.createBookService();
    private final ReadingService readingService = ServiceFactory.createReadingService();

    /** Leitura em andamento de cada livro (para mostrar o progresso no card). */
    private Map<Long, Reading> openReadings = new HashMap<>();

    private record Loaded(List<Book> books, Map<Long, Reading> openReadings) {
    }

    /**
     * Todos os livros carregados do banco; os filtros trabalham em cima dessa
     * lista.
     */
    private List<Book> allBooks = new ArrayList<>();

    /** Rótulo exibido no combo -> status real. */
    private final Map<String, BookStatus> statusByLabel = new LinkedHashMap<>();

    @FXML
    private Label totalBooksLabel;
    @FXML
    private TextField searchField;
    @FXML
    private ComboBox<String> statusFilter;
    @FXML
    private TilePane booksContainer;
    @FXML
    private VBox emptyState;

    @FXML
    private void initialize() {
        setupStatusFilter();

        searchField.textProperty().addListener((obs, old, value) -> applyFilters());
        statusFilter.valueProperty().addListener((obs, old, value) -> applyFilters());

        loadBooks();
    }

    @Override
    public void setNavigationController(NavigationController navigationController) {
        this.navigationController = navigationController;
    }

    @FXML
    private void onAddBook() {
        navigationController.navigateTo(Page.BOOK_FORM);
    }

    // ---------------------------------------------------------------
    // CARGA E FILTROS
    // ---------------------------------------------------------------

    private void setupStatusFilter() {
        statusFilter.getItems().add(ALL);

        for (BookStatus status : BookStatus.values()) {
            String label = statusLabel(status);
            statusByLabel.put(label, status);
            statusFilter.getItems().add(label);
        }

        statusFilter.setValue(ALL);
    }

    /** Carrega os livros em segundo plano para não travar a tela. */
    private void loadBooks() {
        totalBooksLabel.setText("Carregando livros...");

        FxAsync.run(() -> new Loaded(bookService.listBooks(), readingService.openReadingsByBook()),
                loaded -> {
                    allBooks = loaded.books();
                    openReadings = loaded.openReadings();
                    applyFilters();
                },
                error -> {
                    allBooks = new ArrayList<>();
                    applyFilters();
                    totalBooksLabel.setText("Não foi possível carregar os livros.");
                });
    }

    private void applyFilters() {
        String query = searchField.getText() == null
                ? ""
                : searchField.getText().trim().toLowerCase();

        BookStatus selectedStatus = statusByLabel.get(statusFilter.getValue());

        List<Book> filtered = allBooks.stream()
                .filter(book -> selectedStatus == null || book.getStatus() == selectedStatus)
                .filter(book -> query.isEmpty() || matches(book, query))
                .collect(Collectors.toList());

        renderBooks(filtered);
        updateTotalLabel(filtered.size());
    }

    private boolean matches(Book book, String query) {
        if (contains(book.getTitle(), query) || contains(book.getSubtitle(), query)
                || contains(book.getIsbn(), query) || contains(book.getGenre(), query)
                || contains(book.getTags(), query)) {
            return true;
        }
        return book.getAuthors().stream().anyMatch(a -> contains(a.getName(), query));
    }

    private boolean contains(String text, String query) {
        return text != null && text.toLowerCase().contains(query);
    }

    // ---------------------------------------------------------------
    // RENDERIZAÇÃO
    // ---------------------------------------------------------------

    private void renderBooks(List<Book> books) {
        booksContainer.getChildren().clear();

        for (Book book : books) {
            booksContainer.getChildren().add(createBookCard(book));
        }

        boolean empty = books.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);
    }

    private VBox createBookCard(Book book) {
        VBox card = new VBox(12);
        card.getStyleClass().add("book-card");
        card.setPrefWidth(250);

        // Capa (imagem ou capa tipográfica)
        CoverView coverView = new CoverView(116, 170);
        coverView.setTitle(book.getTitle());
        coverView.setCoverSource(book.getCoverUrl());

        HBox cover = new HBox(coverView);
        cover.setAlignment(Pos.CENTER);
        cover.getStyleClass().add("book-cover");

        // Título e autores
        Label title = new Label(book.getTitle());
        title.getStyleClass().add("book-title");
        title.setWrapText(true);

        Label authors = new Label(formatAuthors(book));
        authors.getStyleClass().add("book-author");
        authors.setWrapText(true);

        VBox texts = new VBox(4, title, authors);

        // Rodapé: informações + status
        Label info = new Label(formatInfo(book));
        info.getStyleClass().add("book-genre");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label status = new Label(statusLabel(book.getStatus()));
        status.getStyleClass().add("book-status");
        status.setMinWidth(Region.USE_PREF_SIZE); // o status nunca é cortado

        HBox footer = new HBox(8, info, spacer, status);
        footer.setAlignment(Pos.CENTER_LEFT);

        card.getChildren().addAll(cover, texts);

        // Progresso da leitura em andamento (marcador)
        Reading reading = openReadings.get(book.getId());
        if (reading != null) {
            card.getChildren().add(createProgress(book, reading));
        }

        card.getChildren().add(footer);

        // Clicar no card abre os detalhes do livro
        card.setOnMouseClicked(e -> navigationController.navigateTo(Page.BOOK_DETAILS, book.getId()));
        return card;
    }

    private void updateTotalLabel(int shown) {
        int total = allBooks.size();

        if (shown == total) {
            totalBooksLabel.setText(total == 1
                    ? "1 livro cadastrado"
                    : total + " livros cadastrados");
        } else {
            totalBooksLabel.setText(shown + " de " + total + " livros");
        }
    }

    // ---------------------------------------------------------------
    // FORMATAÇÃO
    // ---------------------------------------------------------------

    private VBox createProgress(Book book, Reading reading) {
        Integer total = book.getTotalPages();
        Double progress = reading.getProgress();

        String text = "Marcador na p. " + reading.getCurrentPage()
                + (total != null && total > 0 ? " de " + total : "")
                + (progress != null ? " · " + Math.round(progress * 100) + "%" : "");
        Label label = new Label(text);
        label.getStyleClass().add("book-progress-label");

        VBox box = new VBox(5, label);
        if (progress != null) {
            ProgressBar bar = new ProgressBar(progress);
            bar.getStyleClass().add("book-progress");
            bar.setMaxWidth(Double.MAX_VALUE);
            box.getChildren().add(bar);
        }
        return box;
    }

    private String formatAuthors(Book book) {
        if (book.getAuthors().isEmpty()) {
            return "Autor desconhecido";
        }
        return book.getAuthors().stream()
                .map(AuthorBook::getName)
                .collect(Collectors.joining(", "));
    }

    private String formatInfo(Book book) {
        List<String> parts = new ArrayList<>();

        if (book.getPublicationYear() != null) {
            parts.add(String.valueOf(book.getPublicationYear()));
        }
        if (book.getTotalPages() != null) {
            parts.add(book.getTotalPages() + " págs.");
        }

        return parts.isEmpty() ? "—" : String.join(" · ", parts);
    }

    private String statusLabel(BookStatus status) {
        return status == null ? "—" : status.getLabel();
    }
}