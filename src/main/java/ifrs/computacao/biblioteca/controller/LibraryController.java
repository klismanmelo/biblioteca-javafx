package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.bdConections.JpaUtil;
import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.repository.BookRepository;
import ifrs.computacao.biblioteca.service.BookService;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class LibraryController implements NavigableController {

    private static final String ALL = "Todos";

    private NavigationController navigationController;

    private final BookService bookService = new BookService(
            new BookRepository(JpaUtil.getEntityManagerFactory()));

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

    private void loadBooks() {
        try {
            allBooks = bookService.listBooks();
        } catch (RuntimeException e) {
            e.printStackTrace();
            allBooks = new ArrayList<>();
        }
        applyFilters();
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
        if (contains(book.getTitle(), query) || contains(book.getIsbn(), query)) {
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

        // Capa
        StackPane cover = new StackPane();
        cover.getStyleClass().add("book-cover");
        cover.getChildren().add(createCoverContent(book));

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

        HBox footer = new HBox(8, info, spacer, status);
        footer.setAlignment(Pos.CENTER_LEFT);

        card.getChildren().addAll(cover, texts, footer);
        return card;
    }

    private javafx.scene.Node createCoverContent(Book book) {
        Label placeholder = new Label("✦");
        placeholder.getStyleClass().add("book-cover-icon");

        String url = book.getCoverUrl();
        if (url == null || url.isBlank()) {
            return placeholder;
        }

        try {
            Image image = new Image(url, 0, 170, true, true, true); // carrega em background
            if (image.isError()) {
                return placeholder;
            }
            ImageView view = new ImageView(image);
            view.setFitHeight(170);
            view.setPreserveRatio(true);
            return view;
        } catch (IllegalArgumentException e) {
            return placeholder;
        }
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

    /** Ajuste os nomes das constantes conforme o seu enum BookStatus. */
    private String statusLabel(BookStatus status) {
        if (status == null) {
            return "—";
        }
        return switch (status.name()) {
            case "TO_READ" -> "Quero ler";
            case "READING" -> "Lendo";
            case "READ" -> "Lido";
            default -> status.name();
        };
    }
}