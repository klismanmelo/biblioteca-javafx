
package ifrs.computacao.biblioteca.navigation;

public enum Page {

    WELCOME("/ifrs/computacao/biblioteca/views/welcome-view.fxml"),
    BOOK_FORM("/ifrs/computacao/biblioteca/views/book-form-view.fxml"),
    BOOK_DETAILS("/ifrs/computacao/biblioteca/views/book-details-view.fxml"),
    BOOK_LIBRARY("/ifrs/computacao/biblioteca/views/library-view.fxml"),
    YEAR("/ifrs/computacao/biblioteca/views/year-view.fxml"),
    AUTHORS("/ifrs/computacao/biblioteca/views/authors-view.fxml");

    private final String path;

    Page(String path) {
        this.path = path;
    }

    public String getPath() {
        return path;
    }
}
