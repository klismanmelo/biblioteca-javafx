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

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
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
import java.util.function.Function;
import java.util.function.Predicate;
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
     * Todos os livros carregados do banco. Os cards e a tabela observam a
     * mesma cadeia de listas: allBooks -> filteredBooks (busca/status) ->
     * sortedBooks (ordenação da tabela).
     */
    private final ObservableList<Book> allBooks = FXCollections.observableArrayList();
    private final FilteredList<Book> filteredBooks = new FilteredList<>(allBooks, book -> true);
    private final SortedList<Book> sortedBooks = new SortedList<>(filteredBooks);

    /** Verdadeiro enquanto a lista ainda está sendo lida do banco. */
    private final BooleanProperty loading = new SimpleBooleanProperty(true);
    private final BooleanProperty loadFailed = new SimpleBooleanProperty(false);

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
    private ScrollPane cardsScroll;
    @FXML
    private TableView<Book> booksTable;
    @FXML
    private ToggleGroup viewModeGroup;
    @FXML
    private ToggleButton cardsToggle;
    @FXML
    private ToggleButton tableToggle;

    @FXML
    private void initialize() {
        setupStatusFilter();
        setupTable();
        setupBindings();

        // Os cards são redesenhados sempre que a lista filtrada/ordenada muda
        sortedBooks.addListener((ListChangeListener<Book>) change -> renderBooks(sortedBooks));

        loadBooks();
    }

    /**
     * Liga a interface às listas observáveis: filtro, contador, estado vazio e
     * alternância entre capas e tabela.
     */
    private void setupBindings() {
        // O filtro é recalculado sozinho quando a busca ou o status mudam
        filteredBooks.predicateProperty().bind(Bindings.createObjectBinding(
                this::buildPredicate, searchField.textProperty(), statusFilter.valueProperty()));

        // Contador: "12 livros cadastrados" ou "3 de 12 livros" (recalculado quando as listas mudam)
        totalBooksLabel.textProperty().bind(Bindings.createStringBinding(
                this::countText, filteredBooks, allBooks, loading, loadFailed));

        // Estado vazio aparece quando a busca não encontra nada
        emptyState.visibleProperty().bind(Bindings.isEmpty(filteredBooks).and(loading.not()));
        emptyState.managedProperty().bind(emptyState.visibleProperty());

        // Capas ou tabela, conforme o botão selecionado
        booksTable.visibleProperty().bind(tableToggle.selectedProperty());
        booksTable.managedProperty().bind(booksTable.visibleProperty());
        cardsScroll.visibleProperty().bind(tableToggle.selectedProperty().not());
        cardsScroll.managedProperty().bind(cardsScroll.visibleProperty());

        // Impede que o grupo fique sem nenhum botão selecionado
        viewModeGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (selected == null && old != null) {
                old.setSelected(true);
            }
        });
    }

    private void setupTable() {
        booksTable.getColumns().setAll(List.of(
                column("Título", 260, Book::getTitle),
                column("Autor(es)", 200, this::formatAuthors),
                column("Status", 130, book -> statusLabel(book.getStatus())),
                column("Páginas", 80, Book::getTotalPages),
                column("Ano", 70, Book::getPublicationYear),
                column("Avaliação", 100, book -> stars(book.getRating()))));

        booksTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        booksTable.setPlaceholder(new Label("Nenhum livro encontrado."));

        // Clicar no cabeçalho ordena; a SortedList segue a ordem da tabela
        sortedBooks.comparatorProperty().bind(booksTable.comparatorProperty());
        booksTable.setItems(sortedBooks);

        // Duplo clique abre os detalhes do livro
        booksTable.setRowFactory(table -> {
            TableRow<Book> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    navigationController.navigateTo(Page.BOOK_DETAILS, row.getItem().getId());
                }
            });
            return row;
        });
    }

    private static <T> TableColumn<Book, T> column(String title, double width, Function<Book, T> value) {
        TableColumn<Book, T> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(value.apply(data.getValue())));
        return column;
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
        loading.set(true);

        FxAsync.run(() -> new Loaded(bookService.listBooks(), readingService.openReadingsByBook()),
                loaded -> {
                    openReadings = loaded.openReadings();
                    allBooks.setAll(loaded.books());
                    loading.set(false);
                },
                error -> {
                    allBooks.clear();
                    loadFailed.set(true);
                    loading.set(false);
                });
    }

    /** Filtro atual: status escolhido no combo + texto da busca. */
    private Predicate<Book> buildPredicate() {
        String query = searchField.getText() == null
                ? ""
                : searchField.getText().trim().toLowerCase();

        BookStatus selectedStatus = statusByLabel.get(statusFilter.getValue());

        return book -> (selectedStatus == null || book.getStatus() == selectedStatus)
                && (query.isEmpty() || matches(book, query));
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

    private String countText() {
        if (loading.get()) {
            return "Carregando livros...";
        }
        if (loadFailed.get()) {
            return "Não foi possível carregar os livros.";
        }

        int shown = filteredBooks.size();
        int total = allBooks.size();

        if (shown == total) {
            return total == 1 ? "1 livro cadastrado" : total + " livros cadastrados";
        }
        return shown + " de " + total + " livros";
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

    private String stars(Integer rating) {
        return rating == null || rating <= 0 ? "—" : "★".repeat(rating);
    }

    private String statusLabel(BookStatus status) {
        return status == null ? "—" : status.getLabel();
    }
}