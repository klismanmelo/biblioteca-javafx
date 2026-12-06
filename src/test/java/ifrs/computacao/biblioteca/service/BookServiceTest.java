package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.repository.AuthorBookRepository;
import ifrs.computacao.biblioteca.repository.BookRepository;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BookServiceTest {

    private Path dbFile;
    private EntityManagerFactory emf;
    private BookService service;
    private AuthorService authorService;

    @BeforeEach
    void setUp() throws Exception {
        dbFile = Files.createTempFile("biblioteca-test", ".db");
        emf = Persistence.createEntityManagerFactory("bdConections_biblioteca",
                Map.of("jakarta.persistence.jdbc.url", "jdbc:sqlite:" + dbFile,
                        "hibernate.show_sql", "false"));
        service = new BookService(new BookRepository(emf));
        authorService = new AuthorService(new AuthorBookRepository(emf));
    }

    @AfterEach
    void tearDown() throws Exception {
        emf.close();
        Files.deleteIfExists(dbFile);
    }

    private static BookInput input(String title, List<String> authors, String isbn,
            String pages, String year) {
        return new BookInput(title, "Subtítulo", authors, "Editora", isbn, "Romance",
                "Português", pages, year, BookStatus.READING, BookPriority.HIGH,
                "clássico, Clássico, releitura", 4, "Sinopse", null);
    }

    @Test
    void registraLivroComTodosOsCampos() {
        Book book = service.registerBook(input("  Dom   Casmurro ",
                List.of("Machado de Assis", "machado de assis"), "978-85-359-0277-8", "256", "1899"));

        Book saved = service.findBook(book.getId()).orElseThrow();
        assertEquals("Dom Casmurro", saved.getTitle());
        assertEquals("Subtítulo", saved.getSubtitle());
        assertEquals("9788535902778", saved.getIsbn());
        assertEquals(256, saved.getTotalPages());
        assertEquals(1899, saved.getPublicationYear());
        assertEquals(BookPriority.HIGH, saved.getPriority());
        assertEquals("clássico, releitura", saved.getTags());
        assertEquals(4, saved.getRating());
        assertEquals(1, saved.getAuthors().size());
        assertNotNull(saved.getCreatedAt());
    }

    @Test
    void validaTodosOsCamposDeUmaVez() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> service.registerBook(input(" ", List.of(), "123", "0", "99999")));

        assertTrue(e.getErrors().containsKey(BookService.FIELD_TITLE));
        assertTrue(e.getErrors().containsKey(BookService.FIELD_ISBN));
        assertTrue(e.getErrors().containsKey(BookService.FIELD_PAGES));
        assertTrue(e.getErrors().containsKey(BookService.FIELD_YEAR));
    }

    @Test
    void rejeitaIsbnComDigitoVerificadorErrado() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> service.registerBook(input("Livro", List.of(), "9788535902779", null, null)));
        assertTrue(e.getErrors().containsKey(BookService.FIELD_ISBN));

        // ISBN-10 válido com X
        assertTrue(BookService.isValidIsbn("080442957X"));
    }

    @Test
    void rejeitaIsbnDuplicadoMasPermiteOMesmoLivroNaEdicao() {
        Book first = service.registerBook(input("Livro A", List.of(), "9788535902778", null, null));

        assertThrows(ValidationException.class,
                () -> service.registerBook(input("Livro B", List.of(), "978-85-359-0277-8", null, null)));

        Book updated = service.updateBook(first.getId(),
                input("Livro A (editado)", List.of("Clarice Lispector"), "9788535902778", "100", "2020"));
        assertEquals("Livro A (editado)", updated.getTitle());
        assertEquals("Clarice Lispector", updated.getAuthors().get(0).getName());
    }

    @Test
    void edicaoSubstituiAutores() {
        Book book = service.registerBook(input("Livro", List.of("Autor 1", "Autor 2"), null, null, null));
        service.updateBook(book.getId(), input("Livro", List.of("Autor 3"), null, null, null));

        Book saved = service.findBook(book.getId()).orElseThrow();
        assertEquals(List.of("Autor 3"), saved.getAuthors().stream().map(a -> a.getName()).toList());
    }

    @Test
    void excluiLivroMasMantemOsAutores() {
        Book book = service.registerBook(input("Livro", List.of("Autor 1"), null, null, null));
        service.deleteBook(book.getId());

        assertTrue(service.findBook(book.getId()).isEmpty());
        assertEquals(1, new AuthorBookRepository(emf).findAll().size());
    }

    @Test
    void criaOsCincoAutoresIniciaisSemDuplicar() {
        authorService.seedInitialAuthors();
        List<String> names = new AuthorBookRepository(emf).findAll().stream()
                .map(a -> a.getName()).toList();
        assertEquals(5, names.size());
        assertTrue(names.contains("Machado de Assis"));
    }
}
