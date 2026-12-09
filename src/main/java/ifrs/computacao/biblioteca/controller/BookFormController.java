package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.AuthorService;
import ifrs.computacao.biblioteca.service.BookInput;
import ifrs.computacao.biblioteca.service.BookService;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.service.ValidationException;
import ifrs.computacao.biblioteca.util.CoverStorage;
import ifrs.computacao.biblioteca.util.CoverView;
import ifrs.computacao.biblioteca.util.FxAsync;
import ifrs.computacao.biblioteca.util.Toast;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public class BookFormController implements NavigableController {

    private static final double COVER_WIDTH = 150;
    private static final double COVER_HEIGHT = 220;

    private NavigationController navigationController;

    private final BookService bookService = ServiceFactory.createBookService();
    private final AuthorService authorService = ServiceFactory.createAuthorService();

    /** Id do livro em edição (null = cadastro novo). */
    private Long editingBookId;

    /** Capa já salva no banco (na edição). */
    private String savedCoverUrl;

    /** Imagem escolhida agora e ainda não copiada para a pasta de capas. */
    private File pendingCoverFile;

    /** Usuário pediu para remover a capa atual. */
    private boolean coverRemoved;

    private final List<String> selectedAuthors = new ArrayList<>();
    private final ObservableList<String> knownAuthors = FXCollections.observableArrayList();
    private boolean updatingAuthorCombo;

    private Integer rating;
    private final List<Label> stars = new ArrayList<>();

    private final Map<String, Node> fieldsByName = new HashMap<>();

    private CoverView coverView;

    // CAMPOS DO FORMULÁRIO

    @FXML
    private Label pageTitleLabel;
    @FXML
    private VBox errorBox;

    @FXML
    private StackPane coverContainer;
    @FXML
    private Button removeCoverButton;

    @FXML
    private TextField titleField;
    @FXML
    private TextField subtitleField;
    @FXML
    private ComboBox<String> authorCombo;
    @FXML
    private FlowPane authorChips;
    @FXML
    private TextField publisherField;
    @FXML
    private TextField isbnField;
    @FXML
    private TextField genreField;
    @FXML
    private TextField languageField;
    @FXML
    private TextField pagesField;
    @FXML
    private TextField yearField;
    @FXML
    private TextArea descriptionArea;

    @FXML
    private ToggleGroup statusGroup;
    @FXML
    private ComboBox<BookPriority> priorityCombo;
    @FXML
    private TextField tagsField;
    @FXML
    private HBox ratingBox;

    @FXML
    private Button saveButton;
    @FXML
    private Button cancelButton;

    // ---------------------------------------------------------------
    // INICIALIZAÇÃO
    // ---------------------------------------------------------------

    @FXML
    private void initialize() {
        setupFieldLimits();
        setupCover();
        setupAuthors();
        setupStatus();
        setupPriority();
        setupRating();
        registerFieldsForErrors();
        loadKnownAuthors();
    }

    @Override
    public void setNavigationController(NavigationController navigationController) {
        this.navigationController = navigationController;
    }

    @Override
    public void onNavigate(Object data) {
        if (data instanceof Long bookId) {
            startEditing(bookId);
        }
    }

    private void setupFieldLimits() {
        limit(titleField, Book.MAX_TITLE);
        limit(subtitleField, Book.MAX_SUBTITLE);
        limit(publisherField, Book.MAX_PUBLISHER);
        limit(genreField, Book.MAX_GENRE);
        limit(languageField, Book.MAX_LANGUAGE);
        limit(tagsField, Book.MAX_TAGS);
        limit(descriptionArea, Book.MAX_DESCRIPTION);
        limit(authorCombo.getEditor(), AuthorBook.MAX_NAME);

        digitsOnly(pagesField, 5);
        digitsOnly(yearField, 4);

        // ISBN: só dígitos, hífen, espaço e X
        isbnField.setTextFormatter(new TextFormatter<>(change -> change.getControlNewText().matches("[0-9Xx\\- ]{0,17}") ? change : null));
    }

    private static void limit(TextInputControl field, int max) {
        UnaryOperator<TextFormatter.Change> filter = change -> change.getControlNewText().length() <= max ? change : null;
        field.setTextFormatter(new TextFormatter<>(filter));
    }

    private static void digitsOnly(TextField field, int maxDigits) {
        String regex = "\\d{0," + maxDigits + "}";
        field.setTextFormatter(new TextFormatter<>(change -> change.getControlNewText().matches(regex) ? change : null));
    }

    // ---------------------------------------------------------------
    // CAPA
    // ---------------------------------------------------------------

    private void setupCover() {
        coverView = new CoverView(COVER_WIDTH, COVER_HEIGHT);
        coverView.setTitle("");
        coverContainer.getChildren().setAll(coverView);

        // A capa tipográfica acompanha o título digitado
        titleField.textProperty().addListener((obs, old, value) -> coverView.setTitle(value));

        coverContainer.setOnDragOver(this::onCoverDragOver);
        coverContainer.setOnDragExited(e -> coverContainer.getStyleClass().remove("drag-over"));
        coverContainer.setOnDragDropped(this::onCoverDragDropped);
    }

    @FXML
    private void onChooseCover() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Escolher imagem de capa");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Imagens (JPG, PNG, GIF, BMP)",
                CoverStorage.EXTENSIONS.stream().map(ext -> "*." + ext).toList()));

        File file = chooser.showOpenDialog(coverContainer.getScene().getWindow());
        if (file != null) {
            useCoverFile(file);
        }
    }

    @FXML
    private void onRemoveCover() {
        pendingCoverFile = null;
        coverRemoved = true;
        coverView.setImage(null);
        updateRemoveCoverButton();
    }

    private void onCoverDragOver(DragEvent event) {
        Dragboard board = event.getDragboard();
        if (board.hasFiles() && board.getFiles().size() == 1) {
            event.acceptTransferModes(TransferMode.COPY);
            if (!coverContainer.getStyleClass().contains("drag-over")) {
                coverContainer.getStyleClass().add("drag-over");
            }
        }
        event.consume();
    }

    private void onCoverDragDropped(DragEvent event) {
        Dragboard board = event.getDragboard();
        boolean done = false;
        if (board.hasFiles() && !board.getFiles().isEmpty()) {
            done = useCoverFile(board.getFiles().get(0));
        }
        coverContainer.getStyleClass().remove("drag-over");
        event.setDropCompleted(done);
        event.consume();
    }

    /** Valida e mostra a imagem escolhida. Ela só é copiada ao salvar. */
    private boolean useCoverFile(File file) {
        String error = CoverStorage.validate(file);
        if (error == null) {
            Image image = new Image(file.toURI().toString());
            if (image.isError()) {
                error = "Não foi possível abrir essa imagem. Tente outro arquivo.";
            } else {
                pendingCoverFile = file;
                coverRemoved = false;
                coverView.setImage(image);
                updateRemoveCoverButton();
                return true;
            }
        }
        showAlert(Alert.AlertType.WARNING, "Imagem inválida", error);
        return false;
    }

    private void updateRemoveCoverButton() {
        boolean hasCover = pendingCoverFile != null || (savedCoverUrl != null && !coverRemoved);
        removeCoverButton.setVisible(hasCover);
        removeCoverButton.setManaged(hasCover);
    }

    // ---------------------------------------------------------------
    // AUTORES
    // ---------------------------------------------------------------

    private void setupAuthors() {
        FilteredList<String> filtered = new FilteredList<>(knownAuthors, name -> true);
        authorCombo.setItems(filtered);

        // Filtra a lista enquanto o usuário digita
        authorCombo.getEditor().textProperty().addListener((obs, old, text) -> {
            // Texto preenchido pela escolha de um item: não refiltra
            if (updatingAuthorCombo || (text != null && text.equals(authorCombo.getValue()))) {
                return;
            }
            String query = text == null ? "" : text.trim().toLowerCase();
            Platform.runLater(() -> {
                filtered.setPredicate(name -> query.isEmpty()
                        || name.toLowerCase().contains(query));
                if (authorCombo.getEditor().isFocused() && !filtered.isEmpty()
                        && !authorCombo.isShowing()) {
                    authorCombo.show();
                }
            });
        });

        // Escolher um item da lista (ou Enter) adiciona o autor
        authorCombo.setOnAction(e -> {
            String chosen = authorCombo.getValue();
            if (!updatingAuthorCombo && chosen != null && !chosen.isBlank()) {
                // Guarda o nome já escolhido: a lista pode mudar antes do runLater
                Platform.runLater(() -> addAuthorAndReset(chosen));
            }
        });
    }

    private void loadKnownAuthors() {
        FxAsync.run(authorService::listAuthorNames,
                knownAuthors::setAll,
                error -> showError("Não foi possível carregar os autores cadastrados."));
    }

    @FXML
    private void onAddAuthor() {
        addAuthorAndReset(authorCombo.getEditor().getText());
    }

    private void addAuthorAndReset(String authorName) {
        addAuthor(authorName);

        updatingAuthorCombo = true;
        try {
            authorCombo.getSelectionModel().clearSelection();
            authorCombo.setValue(null);
            authorCombo.getEditor().clear();
            ((FilteredList<String>) authorCombo.getItems()).setPredicate(name -> true);
        } finally {
            updatingAuthorCombo = false;
        }
        authorCombo.hide();
    }

    private void addAuthor(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return;
        }
        String name = rawName.trim().replaceAll("\\s+", " ");

        // Usa a grafia do autor já cadastrado, se existir
        for (String known : knownAuthors) {
            if (known.equalsIgnoreCase(name)) {
                name = known;
                break;
            }
        }

        final String finalName = name;
        boolean alreadySelected = selectedAuthors.stream().anyMatch(a -> a.equalsIgnoreCase(finalName));
        if (!alreadySelected) {
            selectedAuthors.add(finalName);
            renderAuthorChips();
            clearFieldError(BookService.FIELD_AUTHORS);
        }
    }

    private void renderAuthorChips() {
        authorChips.getChildren().clear();

        for (String author : selectedAuthors) {
            Label label = new Label(author);
            label.getStyleClass().add("author-chip-label");

            Button remove = new Button("✕");
            remove.getStyleClass().add("author-chip-remove");
            remove.setOnAction(e -> {
                selectedAuthors.remove(author);
                renderAuthorChips();
            });

            HBox chip = new HBox(4, label, remove);
            chip.setAlignment(Pos.CENTER_LEFT);
            chip.getStyleClass().add("author-chip");
            authorChips.getChildren().add(chip);
        }
    }

    // ---------------------------------------------------------------
    // STATUS, PRIORIDADE E AVALIAÇÃO
    // ---------------------------------------------------------------

    private void setupStatus() {
        // Impede que o usuário fique sem nenhum status selecionado
        statusGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (selected == null && old != null) {
                old.setSelected(true);
            }
        });
    }

    private BookStatus getSelectedStatus() {
        Toggle selected = statusGroup.getSelectedToggle();
        if (selected == null || selected.getUserData() == null) {
            return BookStatus.TO_READ;
        }
        return BookStatus.valueOf(selected.getUserData().toString());
    }

    private void selectStatus(BookStatus status) {
        for (Toggle toggle : statusGroup.getToggles()) {
            if (status != null && status.name().equals(toggle.getUserData())) {
                toggle.setSelected(true);
                return;
            }
        }
    }

    private void setupPriority() {
        priorityCombo.getItems().setAll(BookPriority.values());
        priorityCombo.setValue(BookPriority.MEDIUM);
    }

    private void setupRating() {
        for (int i = 1; i <= 5; i++) {
            final int value = i;
            Label star = new Label("★");
            star.getStyleClass().add("rating-star");
            star.setOnMouseClicked(e -> {
                // Clicar de novo na mesma estrela limpa a avaliação
                setRating(rating != null && rating == value ? null : value);
            });
            stars.add(star);
        }
        ratingBox.getChildren().setAll(stars);
        setRating(null);
    }

    private void setRating(Integer value) {
        rating = value;
        for (int i = 0; i < stars.size(); i++) {
            Label star = stars.get(i);
            star.getStyleClass().remove("filled");
            if (value != null && i < value) {
                star.getStyleClass().add("filled");
            }
        }
    }

    // ---------------------------------------------------------------
    // EDIÇÃO
    // ---------------------------------------------------------------

    private void startEditing(Long bookId) {
        editingBookId = bookId;
        pageTitleLabel.setText("Editar livro");
        saveButton.setText("Salvar alterações");
        setFormDisabled(true);

        FxAsync.run(() -> bookService.findBook(bookId).orElse(null),
                book -> {
                    setFormDisabled(false);
                    if (book == null) {
                        showAlert(Alert.AlertType.WARNING, "Livro não encontrado",
                                "Esse livro não existe mais na biblioteca.");
                        navigationController.navigateTo(Page.BOOK_LIBRARY);
                        return;
                    }
                    fillForm(book);
                },
                error -> {
                    setFormDisabled(false);
                    showError("Não foi possível carregar o livro.");
                });
    }

    private void fillForm(Book book) {
        titleField.setText(nullToEmpty(book.getTitle()));
        subtitleField.setText(nullToEmpty(book.getSubtitle()));
        publisherField.setText(nullToEmpty(book.getPublisher()));
        isbnField.setText(nullToEmpty(book.getIsbn()));
        genreField.setText(nullToEmpty(book.getGenre()));
        languageField.setText(nullToEmpty(book.getLanguage()));
        pagesField.setText(book.getTotalPages() == null ? "" : book.getTotalPages().toString());
        yearField.setText(book.getPublicationYear() == null ? "" : book.getPublicationYear().toString());
        descriptionArea.setText(nullToEmpty(book.getDescription()));
        tagsField.setText(nullToEmpty(book.getTags()));

        selectedAuthors.clear();
        book.getAuthors().forEach(a -> selectedAuthors.add(a.getName()));
        renderAuthorChips();

        selectStatus(book.getStatus());
        priorityCombo.setValue(book.getPriority() != null ? book.getPriority() : BookPriority.MEDIUM);
        setRating(book.getRating());

        savedCoverUrl = book.getCoverUrl();
        coverView.setTitle(book.getTitle());
        coverView.setCoverSource(savedCoverUrl);
        updateRemoveCoverButton();
    }

    // ---------------------------------------------------------------
    // SALVAR
    // ---------------------------------------------------------------

    @FXML
    private void onSaveBookClick() {
        // Autor digitado mas não adicionado também conta
        addAuthor(authorCombo.getEditor().getText());
        authorCombo.getEditor().clear();

        clearErrors();
        setFormDisabled(true);

        final Long bookId = editingBookId;
        final File newCover = pendingCoverFile;
        final String oldCover = savedCoverUrl;
        final boolean removeOld = coverRemoved;
        final List<String> authors = List.copyOf(selectedAuthors);

        final String title = titleField.getText();
        final String subtitle = subtitleField.getText();
        final String publisher = publisherField.getText();
        final String isbn = isbnField.getText();
        final String genre = genreField.getText();
        final String language = languageField.getText();
        final String pages = pagesField.getText();
        final String year = yearField.getText();
        final BookStatus status = getSelectedStatus();
        final BookPriority priority = priorityCombo.getValue();
        final String tags = tagsField.getText();
        final Integer currentRating = rating;
        final String description = descriptionArea.getText();

        FxAsync.run(() -> {
            String coverUrl = removeOld ? null : oldCover;
            String storedNow = null;
            if (newCover != null) {
                storedNow = CoverStorage.store(newCover);
                coverUrl = storedNow;
            }

            BookInput input = new BookInput(title, subtitle, authors, publisher, isbn,
                    genre, language, pages, year, status, priority, tags,
                    currentRating, description, coverUrl);

            try {
                Book saved = bookId == null
                        ? bookService.registerBook(input)
                        : bookService.updateBook(bookId, input);

                // Capa antiga substituída ou removida: apaga o arquivo
                if (oldCover != null && !oldCover.equals(saved.getCoverUrl())) {
                    CoverStorage.deleteQuietly(oldCover);
                }
                return saved;

            } catch (RuntimeException e) {
                CoverStorage.deleteQuietly(storedNow); // desfaz a cópia
                throw e;
            }
        }, saved -> {
            setFormDisabled(false);
            javafx.stage.Window window = saveButton.getScene().getWindow();
            navigationController.navigateTo(Page.BOOK_DETAILS, saved.getId());
            Toast.success(window, bookId == null
                    ? "Livro cadastrado com sucesso."
                    : "Alterações do livro salvas.");
        }, error -> {
            setFormDisabled(false);
            if (error instanceof ValidationException validation) {
                showValidationErrors(validation.getErrors());
            } else if (error instanceof IllegalArgumentException) {
                showError(error.getMessage());
            } else {
                showAlert(Alert.AlertType.ERROR, "Erro ao salvar",
                        "Não foi possível salvar o livro. Tente novamente.");
            }
        });
    }

    private void setFormDisabled(boolean disabled) {
        saveButton.setDisable(disabled);
        cancelButton.setDisable(disabled);
    }

    // ---------------------------------------------------------------
    // ERROS
    // ---------------------------------------------------------------

    private void registerFieldsForErrors() {
        fieldsByName.put(BookService.FIELD_TITLE, titleField);
        fieldsByName.put(BookService.FIELD_SUBTITLE, subtitleField);
        fieldsByName.put(BookService.FIELD_AUTHORS, authorCombo);
        fieldsByName.put(BookService.FIELD_PUBLISHER, publisherField);
        fieldsByName.put(BookService.FIELD_ISBN, isbnField);
        fieldsByName.put(BookService.FIELD_GENRE, genreField);
        fieldsByName.put(BookService.FIELD_LANGUAGE, languageField);
        fieldsByName.put(BookService.FIELD_PAGES, pagesField);
        fieldsByName.put(BookService.FIELD_YEAR, yearField);
        fieldsByName.put(BookService.FIELD_TAGS, tagsField);
        fieldsByName.put(BookService.FIELD_RATING, ratingBox);
        fieldsByName.put(BookService.FIELD_DESCRIPTION, descriptionArea);

        // Ao corrigir um campo, o destaque de erro some
        fieldsByName.forEach((name, node) -> {
            if (node instanceof TextInputControl input) {
                input.textProperty().addListener((obs, old, value) -> clearFieldError(name));
            }
        });
    }

    private void showValidationErrors(Map<String, String> errors) {
        errorBox.getChildren().clear();
        errors.forEach((field, message) -> {
            Node node = fieldsByName.get(field);
            if (node != null && !node.getStyleClass().contains("field-error")) {
                node.getStyleClass().add("field-error");
            }
            Label label = new Label("• " + message);
            label.getStyleClass().add("error-text");
            label.setWrapText(true);
            errorBox.getChildren().add(label);
        });
        errorBox.setVisible(true);
        errorBox.setManaged(true);

        Node first = fieldsByName.get(errors.keySet().iterator().next());
        if (first != null) {
            first.requestFocus();
        }
    }

    private void showError(String message) {
        showValidationErrors(Map.of("", message));
    }

    private void clearFieldError(String field) {
        Node node = fieldsByName.get(field);
        if (node == null || !node.getStyleClass().remove("field-error")) {
            return;
        }
        // Quando todos os campos com erro forem corrigidos, esconde o aviso
        boolean anyError = fieldsByName.values().stream()
                .anyMatch(n -> n.getStyleClass().contains("field-error"));
        if (!anyError) {
            errorBox.getChildren().clear();
            errorBox.setVisible(false);
            errorBox.setManaged(false);
        }
    }

    private void clearErrors() {
        fieldsByName.values().forEach(n -> n.getStyleClass().remove("field-error"));
        errorBox.getChildren().clear();
        errorBox.setVisible(false);
        errorBox.setManaged(false);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    // ---------------------------------------------------------------
    // CANCELAR
    // ---------------------------------------------------------------

    @FXML
    private void onBackClick() {
        if (editingBookId != null) {
            navigationController.navigateTo(Page.BOOK_DETAILS, editingBookId);
        } else {
            navigationController.navigateTo(Page.BOOK_LIBRARY);
        }
    }
}
