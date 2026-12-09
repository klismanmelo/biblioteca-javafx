package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.AuthorBook;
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

class AuthorServiceTest {

    private Path dbFile;
    private EntityManagerFactory emf;
    private AuthorService authors;
    private BookService books;

    @BeforeEach
    void setUp() throws Exception {
        dbFile = Files.createTempFile("biblioteca-autores", ".db");
        emf = Persistence.createEntityManagerFactory("bdConections_biblioteca",
                Map.of("jakarta.persistence.jdbc.url", "jdbc:sqlite:" + dbFile,
                        "hibernate.show_sql", "false"));
        authors = new AuthorService(new AuthorBookRepository(emf));
        books = new BookService(new BookRepository(emf));
    }

    @AfterEach
    void tearDown() throws Exception {
        emf.close();
        Files.deleteIfExists(dbFile);
    }

    private AuthorBook find(String name) {
        return authors.listAuthors().stream()
                .filter(a -> a.getName().equals(name))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void cadastraEditaEExcluiAutor() {
        AuthorBook created = authors.saveAuthor(null, "  Ursula K. Le Guin ", "Americana", "Ficção científica");
        assertEquals("Ursula K. Le Guin", find("Ursula K. Le Guin").getName());

        authors.saveAuthor(created.getId(), "Ursula Le Guin", "Estadunidense", null);
        AuthorBook edited = find("Ursula Le Guin");
        assertEquals("Estadunidense", edited.getNationality());
        assertNull(edited.getBiography());

        authors.deleteAuthor(created.getId());
        assertTrue(authors.listAuthors().stream().noneMatch(a -> a.getId().equals(created.getId())));
    }

    @Test
    void validaNomeObrigatorioERepetido() {
        ValidationException empty = assertThrows(ValidationException.class,
                () -> authors.saveAuthor(null, "   ", null, null));
        assertTrue(empty.getErrors().containsKey(AuthorService.FIELD_NAME));

        authors.saveAuthor(null, "Italo Calvino", null, null);
        ValidationException repeated = assertThrows(ValidationException.class,
                () -> authors.saveAuthor(null, "italo calvino", null, null));
        assertTrue(repeated.getErrors().containsKey(AuthorService.FIELD_NAME));
    }

    @Test
    void naoExcluiAutorQueTemLivros() {
        books.registerBook(new BookInput("Dom Casmurro", null, List.of("Machado de Assis"), null, null,
                null, null, "256", "1899", BookStatus.TO_READ, BookPriority.MEDIUM, null, null, null, null));
        AuthorBook machado = find("Machado de Assis");
        assertEquals(1, machado.getBooks().size());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> authors.deleteAuthor(machado.getId()));
        assertTrue(error.getMessage().contains("1 livro"));
        assertDoesNotThrow(() -> find("Machado de Assis"));
    }
}
