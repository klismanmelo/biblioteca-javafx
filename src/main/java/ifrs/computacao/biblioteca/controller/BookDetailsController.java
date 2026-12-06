package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.BookService;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.util.CoverView;
import ifrs.computacao.biblioteca.util.FxAsync;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class BookDetailsController implements NavigableController {

    private static final String NOT_INFORMED = "Não informado";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private NavigationController navigationController;

    private final BookService bookService = ServiceFactory.createBookService();

    private Long bookId;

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
        showMessage("Carregando livro...");

        FxAsync.run(() -> bookService.findBook(bookId).orElse(null),
                book -> {
                    if (book == null) {
                        showMessage("Esse livro não foi encontrado.");
                    } else {
                        showBook(book);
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
        }, ignored -> navigationController.navigateTo(Page.BOOK_LIBRARY), error -> {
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
