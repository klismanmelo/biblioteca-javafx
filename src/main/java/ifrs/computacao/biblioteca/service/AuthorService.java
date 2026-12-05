package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.repository.AuthorBookRepository;

import java.util.List;

public class AuthorService {

    /**
     * Autores iniciais do sistema (provisório, até existir uma tela de
     * autores).
     */
    private static final List<AuthorBook> INITIAL_AUTHORS = List.of(
            new AuthorBook("Machado de Assis", "Brasileira", null),
            new AuthorBook("Clarice Lispector", "Brasileira", null),
            new AuthorBook("Gabriel García Márquez", "Colombiana", null),
            new AuthorBook("Jane Austen", "Britânica", null),
            new AuthorBook("George Orwell", "Britânica", null));

    private static volatile boolean seeded = false;

    private final AuthorBookRepository authorRepository;

    public AuthorService(AuthorBookRepository authorRepository) {
        this.authorRepository = authorRepository;
    }

    /**
     * Cadastra os autores iniciais que ainda não existirem.
     * Pode ser chamado várias vezes: só roda de fato uma vez por execução.
     */
    public void seedInitialAuthors() {
        synchronized (AuthorService.class) {
            if (seeded) {
                return;
            }
            seed();
            seeded = true;
        }
    }

    private void seed() {
        for (AuthorBook template : INITIAL_AUTHORS) {
            if (!authorRepository.existsByName(template.getName())) {
                authorRepository.save(new AuthorBook(
                        template.getName(),
                        template.getNationality(),
                        template.getBiography()));
            }
        }
    }

    /** Nomes de todos os autores cadastrados, em ordem alfabética. */
    public List<String> listAuthorNames() {
        seedInitialAuthors();
        return authorRepository.findAll().stream()
                .map(AuthorBook::getName)
                .toList();
    }
}
