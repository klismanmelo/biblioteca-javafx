package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.repository.AuthorBookRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AuthorService {

    public static final String FIELD_NAME = "name";
    public static final String FIELD_NATIONALITY = "nationality";
    public static final String FIELD_BIOGRAPHY = "biography";

    public static final int MAX_NATIONALITY = 100;
    public static final int MAX_BIOGRAPHY = 2000;

    /** Autores sugeridos no primeiro uso; podem ser editados ou excluídos na tela de autores. */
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

    /** Autores com os livros já carregados, em ordem alfabética. */
    public List<AuthorBook> listAuthors() {
        seedInitialAuthors();
        return authorRepository.findAllWithBooks();
    }

    /**
     * Cadastra (authorId nulo) ou edita um autor.
     *
     * @throws ValidationException se algum campo for inválido
     */
    public AuthorBook saveAuthor(Long authorId, String name, String nationality, String biography) {
        String cleanName = trimToNull(name);
        String cleanNationality = trimToNull(nationality);
        String cleanBiography = trimToNull(biography);

        Map<String, String> errors = new LinkedHashMap<>();
        if (cleanName == null) {
            errors.put(FIELD_NAME, "Informe o nome do autor.");
        } else if (cleanName.length() > AuthorBook.MAX_NAME) {
            errors.put(FIELD_NAME, "O nome pode ter no máximo " + AuthorBook.MAX_NAME + " caracteres.");
        } else if (authorRepository.existsByNameExcept(cleanName, authorId)) {
            errors.put(FIELD_NAME, "Já existe um autor chamado \"" + cleanName + "\".");
        }
        if (cleanNationality != null && cleanNationality.length() > MAX_NATIONALITY) {
            errors.put(FIELD_NATIONALITY, "A nacionalidade pode ter no máximo " + MAX_NATIONALITY + " caracteres.");
        }
        if (cleanBiography != null && cleanBiography.length() > MAX_BIOGRAPHY) {
            errors.put(FIELD_BIOGRAPHY, "A biografia pode ter no máximo " + MAX_BIOGRAPHY + " caracteres.");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        if (authorId == null) {
            return authorRepository.save(new AuthorBook(cleanName, cleanNationality, cleanBiography));
        }
        return authorRepository.update(authorId, author -> {
            author.setName(cleanName);
            author.setNationality(cleanNationality);
            author.setBiography(cleanBiography);
        });
    }

    /** Exclui o autor; só é permitido quando ele não está em nenhum livro. */
    public void deleteAuthor(Long authorId) {
        authorRepository.deleteById(authorId);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
