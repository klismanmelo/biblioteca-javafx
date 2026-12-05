
package ifrs.computacao.biblioteca.navigation;

public interface NavigableController {

    void setNavigationController(NavigationController navigationController);

    /**
     * Chamado depois de {@link #setNavigationController}, com o dado passado
     * em {@link NavigationController#navigateTo(Page, Object)} (por exemplo,
     * o id do livro). É null quando a página é aberta sem parâmetro.
     */
    default void onNavigate(Object data) {
    }
}
