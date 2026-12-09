package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.service.AuthorService;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.service.ValidationException;
import ifrs.computacao.biblioteca.util.FxAsync;
import ifrs.computacao.biblioteca.util.Toast;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * CRUD de autores: lista com busca à esquerda e formulário de
 * cadastro/edição à direita.
 */
public class AuthorsController implements NavigableController {

    private final AuthorService authorService = ServiceFactory.createAuthorService();

    private final ObservableList<AuthorBook> authors = FXCollections.observableArrayList();
    private final FilteredList<AuthorBook> filteredAuthors = new FilteredList<>(authors, a -> true);

    /** Autor em edição; nulo quando o formulário é de cadastro. */
    private final ObjectProperty<AuthorBook> editing = new SimpleObjectProperty<>();
    private final BooleanProperty busy = new SimpleBooleanProperty(false);

    @FXML
    private Label countLabel;
    @FXML
    private TextField searchField;
    @FXML
    private ListView<AuthorBook> authorsList;
    @FXML
    private Label formTitleLabel;
    @FXML
    private Label errorLabel;
    @FXML
    private TextField nameField;
    @FXML
    private TextField nationalityField;
    @FXML
    private TextArea biographyArea;
    @FXML
    private Label biographyCounter;
    @FXML
    private Label booksLabel;
    @FXML
    private Button deleteButton;
    @FXML
    private Button cancelButton;
    @FXML
    private Button saveButton;

    @FXML
    private void initialize() {
        authorsList.setItems(filteredAuthors);
        authorsList.setCellFactory(list -> new AuthorCell());
        authorsList.setPlaceholder(new Label("Nenhum autor encontrado."));

        limitLength(nameField, AuthorBook.MAX_NAME);
        limitLength(nationalityField, AuthorService.MAX_NATIONALITY);
        biographyArea.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= AuthorService.MAX_BIOGRAPHY ? change : null));

        setupBindings();

        // Selecionar um autor na lista abre ele no formulário
        authorsList.getSelectionModel().selectedItemProperty().addListener((obs, old, author) -> {
            if (author != null) {
                fillForm(author);
            }
        });

        loadAuthors(null);
    }

    @Override
    public void setNavigationController(NavigationController navigationController) {
        // Tela sem navegação para outras páginas
    }

    private void setupBindings() {
        // Busca por nome ou nacionalidade
        filteredAuthors.predicateProperty().bind(Bindings.createObjectBinding(() -> {
            String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
            return author -> query.isEmpty()
                    || contains(author.getName(), query)
                    || contains(author.getNationality(), query);
        }, searchField.textProperty()));

        countLabel.textProperty().bind(Bindings.createStringBinding(() -> {
            int shown = filteredAuthors.size();
            int total = authors.size();
            if (shown != total) {
                return shown + " de " + total + " autores";
            }
            return total == 1 ? "1 autor cadastrado" : total + " autores cadastrados";
        }, filteredAuthors, authors));

        formTitleLabel.textProperty().bind(Bindings.when(editing.isNull())
                .then("Novo autor")
                .otherwise("Editar autor"));

        biographyCounter.textProperty().bind(Bindings.createStringBinding(
                () -> biographyArea.getText().length() + " / " + AuthorService.MAX_BIOGRAPHY,
                biographyArea.textProperty()));

        // Salvar só com nome preenchido; excluir só com um autor em edição
        BooleanBinding nameBlank = Bindings.createBooleanBinding(
                () -> nameField.getText() == null || nameField.getText().isBlank(),
                nameField.textProperty());
        saveButton.disableProperty().bind(nameBlank.or(busy));
        deleteButton.disableProperty().bind(editing.isNull().or(busy));
        cancelButton.disableProperty().bind(busy);
    }

    // ---------------------------------------------------------------
    // CARGA
    // ---------------------------------------------------------------

    /** Recarrega a lista e, se informado, volta a selecionar o autor. */
    private void loadAuthors(Long selectId) {
        FxAsync.run(authorService::listAuthors, loaded -> {
            authors.setAll(loaded);
            if (selectId == null) {
                clearForm();
                return;
            }
            authors.stream()
                    .filter(a -> Objects.equals(a.getId(), selectId))
                    .findFirst()
                    .ifPresentOrElse(a -> authorsList.getSelectionModel().select(a), this::clearForm);
        }, error -> showError("Não foi possível carregar os autores."));
    }

    // ---------------------------------------------------------------
    // FORMULÁRIO
    // ---------------------------------------------------------------

    private void fillForm(AuthorBook author) {
        hideError();
        editing.set(author);
        nameField.setText(author.getName());
        nationalityField.setText(nullToEmpty(author.getNationality()));
        biographyArea.setText(nullToEmpty(author.getBiography()));
        booksLabel.setText(formatBooks(author.getBooks()));
    }

    private void clearForm() {
        hideError();
        authorsList.getSelectionModel().clearSelection();
        editing.set(null);
        nameField.clear();
        nationalityField.clear();
        biographyArea.clear();
        booksLabel.setText("—");
        nameField.requestFocus();
    }

    @FXML
    private void onNewClick() {
        clearForm();
    }

    @FXML
    private void onSaveClick() {
        hideError();
        busy.set(true);

        AuthorBook current = editing.get();
        Long authorId = current == null ? null : current.getId();
        String name = nameField.getText();
        String nationality = nationalityField.getText();
        String biography = biographyArea.getText();

        FxAsync.run(() -> authorService.saveAuthor(authorId, name, nationality, biography), saved -> {
            busy.set(false);
            loadAuthors(saved.getId());
            Toast.success(window(), authorId == null
                    ? "Autor cadastrado com sucesso."
                    : "Autor atualizado com sucesso.");
        }, error -> {
            busy.set(false);
            if (error instanceof ValidationException validation) {
                showFormError("• " + String.join("\n• ", validation.getErrors().values()));
            } else if (error instanceof IllegalArgumentException) {
                showFormError(error.getMessage());
            } else {
                showError("Não foi possível salvar o autor. Tente novamente.");
            }
        });
    }

    @FXML
    private void onDeleteClick() {
        AuthorBook author = editing.get();
        if (author == null) {
            return;
        }
        if (!ReadingDialogs.confirm(window(), "Excluir autor", "Excluir \"" + author.getName() + "\"?",
                "Essa ação não pode ser desfeita.")) {
            return;
        }

        busy.set(true);
        FxAsync.run(() -> {
            authorService.deleteAuthor(author.getId());
            return null;
        }, ignored -> {
            busy.set(false);
            loadAuthors(null);
            Toast.success(window(), "Autor excluído.");
        }, error -> {
            busy.set(false);
            showError(error instanceof IllegalArgumentException
                    ? error.getMessage()
                    : "Não foi possível excluir o autor. Tente novamente.");
        });
    }

    // ---------------------------------------------------------------
    // MENSAGENS
    // ---------------------------------------------------------------

    private void showFormError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(window());
        alert.setTitle("Algo deu errado");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private Window window() {
        return authorsList.getScene() == null ? null : authorsList.getScene().getWindow();
    }

    // ---------------------------------------------------------------
    // AUXILIARES
    // ---------------------------------------------------------------

    private static String formatBooks(List<Book> books) {
        if (books.isEmpty()) {
            return "Nenhum livro deste autor ainda.";
        }
        return books.stream()
                .map(Book::getTitle)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(" · "));
    }

    private static void limitLength(TextField field, int max) {
        field.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= max ? change : null));
    }

    private static boolean contains(String text, String query) {
        return text != null && text.toLowerCase().contains(query);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Célula da lista: nome, nacionalidade e quantidade de livros. */
    private static final class AuthorCell extends ListCell<AuthorBook> {
        @Override
        protected void updateItem(AuthorBook author, boolean empty) {
            super.updateItem(author, empty);
            if (empty || author == null) {
                setGraphic(null);
                setText(null);
                return;
            }

            Label name = new Label(author.getName());
            name.getStyleClass().add("author-name");
            Label meta = new Label(author.getNationality() == null ? "Nacionalidade não informada"
                    : author.getNationality());
            meta.getStyleClass().add("author-meta");

            int count = author.getBooks().size();
            Label books = new Label(count == 1 ? "1 livro" : count + " livros");
            books.getStyleClass().add("author-count");
            books.setMinWidth(Region.USE_PREF_SIZE);

            VBox texts = new VBox(2, name, meta);
            HBox.setHgrow(texts, Priority.ALWAYS);
            HBox row = new HBox(12, texts, books);
            row.setAlignment(Pos.CENTER_LEFT);

            setText(null);
            setGraphic(row);
        }
    }
}
