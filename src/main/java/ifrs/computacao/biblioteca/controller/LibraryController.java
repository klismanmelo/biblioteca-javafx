package ifrs.computacao.biblioteca.controller;

import ifrs.computacao.biblioteca.navigation.NavigableController;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;

import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

public class LibraryController implements NavigableController {

    private NavigationController navigationController;

    @FXML
    private Label totalBooksLabel;
    @FXML
    private TextField searchField;
    @FXML
    private ComboBox<String> genreFilter;
    @FXML
    private ComboBox<String> statusFilter;
    @FXML
    private TilePane booksContainer;
    @FXML
    private VBox emptyState;

    @FXML
    private void initialize() {
        // Por enquanto só preenche os filtros. A busca no banco vem depois.
        statusFilter.getItems().setAll("Todos", "Disponível", "Lendo", "Lido");
        genreFilter.getItems().setAll("Todos", "Romance", "Ficção", "Não ficção");
    }

    @Override
    public void setNavigationController(NavigationController navigationController) {
        this.navigationController = navigationController;
    }

    @FXML
    private void onAddBook() {
        navigationController.navigateTo(Page.BOOK_FORM);
    }
}