package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.repository.BookRepository;
import ifrs.computacao.biblioteca.util.CoverStorage;

import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class BookService {

    // Identificadores dos campos (usados para destacar erros na tela)
    public static final String FIELD_TITLE = "title";
    public static final String FIELD_SUBTITLE = "subtitle";
    public static final String FIELD_AUTHORS = "authors";
    public static final String FIELD_PUBLISHER = "publisher";
    public static final String FIELD_ISBN = "isbn";
    public static final String FIELD_GENRE = "genre";
    public static final String FIELD_LANGUAGE = "language";
    public static final String FIELD_PAGES = "pages";
    public static final String FIELD_YEAR = "year";
    public static final String FIELD_TAGS = "tags";
    public static final String FIELD_RATING = "rating";
    public static final String FIELD_DESCRIPTION = "description";

    public static final int MAX_PAGES = 50_000;
    public static final int MAX_AUTHORS = 10;
    public static final int MAX_TAG_COUNT = 10;
    public static final int MAX_TAG_LENGTH = 30;

    private final BookRepository bookRepository;

    public BookService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    /**
     * Cadastra um novo livro na biblioteca.
     *
     * @throws ValidationException se algum campo for inválido
     */
    public Book registerBook(BookInput input) {
        Book book = new Book();
        List<String> authors = validateAndFill(book, input, null);
        return bookRepository.save(book, authors);
    }

    /**
     * Atualiza um livro existente.
     *
     * @throws ValidationException se algum campo for inválido
     */
    public Book updateBook(Long id, BookInput input) {
        if (id == null) {
            throw new IllegalArgumentException("Livro não informado.");
        }
        Book data = new Book();
        List<String> authors = validateAndFill(data, input, id);
        return bookRepository.update(id, data, authors);
    }

    /**
     * Exclui um livro da biblioteca e apaga a imagem de capa dele.
     */
    public void deleteBook(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Livro não informado.");
        }
        bookRepository.deleteById(id)
                .ifPresent(book -> CoverStorage.deleteQuietly(book.getCoverUrl()));
    }

    /** Busca um livro (com autores) pelo id. */
    public Optional<Book> findBook(Long id) {
        return bookRepository.findById(id);
    }

    /** Lista todos os livros cadastrados, ordenados por título. */
    public List<Book> listBooks() {
        return bookRepository.findAll();
    }

    // ---------------------------------------------------------------
    // VALIDAÇÃO
    // ---------------------------------------------------------------

    /**
     * Valida todos os campos de uma vez (para mostrar todos os erros juntos)
     * e preenche {@code book}. Retorna os nomes dos autores normalizados.
     */
    private List<String> validateAndFill(Book book, BookInput in, Long currentId) {

        Map<String, String> errors = new LinkedHashMap<>();

        // Título (obrigatório)
        String title = clean(in.title());
        if (title == null) {
            errors.put(FIELD_TITLE, "O título do livro é obrigatório.");
        } else {
            checkLength(errors, FIELD_TITLE, "O título", title, Book.MAX_TITLE);
        }

        String subtitle = clean(in.subtitle());
        checkLength(errors, FIELD_SUBTITLE, "O subtítulo", subtitle, Book.MAX_SUBTITLE);

        // Autores
        List<String> authors = normalizeList(in.authors());
        if (authors.size() > MAX_AUTHORS) {
            errors.put(FIELD_AUTHORS, "Informe no máximo " + MAX_AUTHORS + " autores.");
        }
        for (String author : authors) {
            if (author.length() > AuthorBook.MAX_NAME) {
                errors.put(FIELD_AUTHORS, "O nome do autor \"" + abbreviate(author)
                        + "\" passa de " + AuthorBook.MAX_NAME + " caracteres.");
                break;
            }
        }

        String publisher = clean(in.publisher());
        checkLength(errors, FIELD_PUBLISHER, "A editora", publisher, Book.MAX_PUBLISHER);

        // ISBN
        String isbn = normalizeIsbn(in.isbn());
        if (isbn != null) {
            if (!isValidIsbn(isbn)) {
                errors.put(FIELD_ISBN,
                        "ISBN inválido. Use 10 ou 13 dígitos (ex.: 978-85-359-0277-8).");
            } else {
                Optional<Book> sameIsbn = bookRepository.findByIsbn(isbn);
                if (sameIsbn.isPresent() && !sameIsbn.get().getId().equals(currentId)) {
                    errors.put(FIELD_ISBN, "Já existe um livro cadastrado com esse ISBN.");
                }
            }
        }

        String genre = clean(in.genre());
        checkLength(errors, FIELD_GENRE, "O gênero", genre, Book.MAX_GENRE);

        String language = clean(in.language());
        checkLength(errors, FIELD_LANGUAGE, "O idioma", language, Book.MAX_LANGUAGE);

        // Páginas
        Integer pages = parseInteger(in.pages());
        if (clean(in.pages()) != null && (pages == null || pages < 1 || pages > MAX_PAGES)) {
            errors.put(FIELD_PAGES, "Páginas deve ser um número entre 1 e " + MAX_PAGES + ".");
            pages = null;
        }

        // Ano
        int maxYear = Year.now().getValue() + 1;
        Integer year = parseInteger(in.year());
        if (clean(in.year()) != null && (year == null || year < 1 || year > maxYear)) {
            errors.put(FIELD_YEAR, "Ano deve ser um número entre 1 e " + maxYear + ".");
            year = null;
        }

        // Tags
        List<String> tags = normalizeList(splitComma(in.tags()));
        if (tags.size() > MAX_TAG_COUNT) {
            errors.put(FIELD_TAGS, "Use no máximo " + MAX_TAG_COUNT + " tags.");
        } else if (tags.stream().anyMatch(t -> t.length() > MAX_TAG_LENGTH)) {
            errors.put(FIELD_TAGS, "Cada tag pode ter no máximo " + MAX_TAG_LENGTH + " caracteres.");
        }

        // Avaliação
        Integer rating = in.rating();
        if (rating != null && rating == 0) {
            rating = null;
        }
        if (rating != null && (rating < 1 || rating > 5)) {
            errors.put(FIELD_RATING, "A avaliação deve ser de 1 a 5 estrelas.");
        }

        String description = clean(in.description());
        checkLength(errors, FIELD_DESCRIPTION, "A sinopse", description, Book.MAX_DESCRIPTION);

        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        book.setTitle(title);
        book.setSubtitle(subtitle);
        book.setPublisher(publisher);
        book.setIsbn(isbn);
        book.setGenre(genre);
        book.setLanguage(language);
        book.setTotalPages(pages);
        book.setPublicationYear(year);
        book.setTags(tags.isEmpty() ? null : String.join(", ", tags));
        book.setRating(rating);
        book.setDescription(description);
        book.setCoverUrl(clean(in.coverUrl()));
        book.setStatus(in.status() != null ? in.status() : BookStatus.TO_READ);
        book.setPriority(in.priority() != null ? in.priority() : BookPriority.MEDIUM);

        return authors;
    }

    private static void checkLength(Map<String, String> errors, String field,
            String name, String value, int max) {
        if (value != null && value.length() > max) {
            errors.put(field, name + " pode ter no máximo " + max + " caracteres.");
        }
    }

    /** Remove espaços extras; texto vazio vira null. */
    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim().replaceAll("\\s+", " ");
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Integer parseInteger(String value) {
        String text = clean(value);
        if (text == null) {
            return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<String> splitComma(String text) {
        if (text == null) {
            return List.of();
        }
        return List.of(text.split(","));
    }

    /** Limpa, remove vazios e duplicados (sem diferenciar maiúsculas). */
    private static List<String> normalizeList(List<String> values) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String value : values) {
            String item = clean(value);
            if (item != null) {
                unique.putIfAbsent(item.toLowerCase(), item);
            }
        }
        return new ArrayList<>(unique.values());
    }

    private static String abbreviate(String text) {
        return text.length() <= 30 ? text : text.substring(0, 27) + "...";
    }

    /** Normaliza ISBN removendo espaços e hífens (X final em maiúsculo). */
    static String normalizeIsbn(String isbn) {
        if (isbn == null || isbn.isBlank()) {
            return null;
        }
        return isbn.replaceAll("[\\s-]", "").toUpperCase();
    }

    /** Confere o formato e o dígito verificador de ISBN-10 ou ISBN-13. */
    static boolean isValidIsbn(String isbn) {
        if (isbn.matches("\\d{9}[\\dX]")) {
            int sum = 0;
            for (int i = 0; i < 10; i++) {
                char c = isbn.charAt(i);
                int digit = (c == 'X') ? 10 : c - '0';
                sum += digit * (10 - i);
            }
            return sum % 11 == 0;
        }
        if (isbn.matches("\\d{13}")) {
            int sum = 0;
            for (int i = 0; i < 13; i++) {
                int digit = isbn.charAt(i) - '0';
                sum += (i % 2 == 0) ? digit : digit * 3;
            }
            return sum % 10 == 0;
        }
        return false;
    }
}
