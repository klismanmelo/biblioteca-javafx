package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;

import java.util.List;

/**
 * Dados do formulário de livro, do jeito que o usuário digitou.
 * A conversão e a validação ficam no {@link BookService}.
 */
public record BookInput(
        String title,
        String subtitle,
        List<String> authors,
        String publisher,
        String isbn,
        String genre,
        String language,
        String pages,
        String year,
        BookStatus status,
        BookPriority priority,
        String tags,
        Integer rating,
        String description,
        String coverUrl) {

    public BookInput {
        authors = authors == null ? List.of() : List.copyOf(authors);
    }
}
