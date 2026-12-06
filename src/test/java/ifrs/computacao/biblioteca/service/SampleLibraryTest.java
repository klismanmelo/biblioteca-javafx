package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.repository.BookRepository;
import ifrs.computacao.biblioteca.util.CoverStorage;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SampleLibraryTest {

    private Path dbFile;
    private EntityManagerFactory emf;
    private BookService service;
    private final byte[] jpeg = new byte[5000];
    private boolean markerExisted;

    @BeforeEach
    void setUp() throws Exception {
        dbFile = Files.createTempFile("biblioteca-sample", ".db");
        emf = Persistence.createEntityManagerFactory("bdConections_biblioteca",
                Map.of("jakarta.persistence.jdbc.url", "jdbc:sqlite:" + dbFile,
                        "hibernate.show_sql", "false"));
        service = new BookService(new BookRepository(emf));

        // "JPEG" falso devolvido no lugar do download
        jpeg[0] = (byte) 0xFF;
        jpeg[1] = (byte) 0xD8;
        // Não mexe no marcador real do projeto: guarda o estado e restaura depois
        markerExisted = Files.exists(SampleLibrary.MARKER);
        Files.deleteIfExists(SampleLibrary.MARKER);
    }

    @AfterEach
    void tearDown() throws Exception {
        for (Book book : service.listBooks()) {
            CoverStorage.deleteQuietly(book.getCoverUrl());
        }
        Files.deleteIfExists(SampleLibrary.MARKER);
        if (markerExisted) {
            Files.writeString(SampleLibrary.MARKER, "Livros de exemplo já importados.\n");
        }
        emf.close();
        Files.deleteIfExists(dbFile);
    }

    @Test
    void importaTodosOsExemplosComCapaUmaUnicaVez() {
        SampleLibrary library = new SampleLibrary(service, coverId -> jpeg);

        assertEquals(SampleLibrary.BOOKS.size(), library.importIfNeeded());

        List<Book> books = service.listBooks();
        assertEquals(SampleLibrary.BOOKS.size(), books.size());
        assertTrue(books.stream().allMatch(b -> b.getCoverUrl() != null
                && Files.exists(Path.of(b.getCoverUrl()))));

        // Excluir um exemplo não faz ele voltar
        service.deleteBook(books.get(0).getId());
        assertEquals(0, library.importIfNeeded());
        assertEquals(SampleLibrary.BOOKS.size() - 1, service.listBooks().size());
    }

    @Test
    void semCapaOLivroNaoEntraETentaDeNovoDepois() {
        SampleLibrary library = new SampleLibrary(service, coverId -> {
            throw new IOException("sem internet");
        });

        assertEquals(0, library.importIfNeeded());
        assertTrue(service.listBooks().isEmpty());
        assertFalse(Files.exists(SampleLibrary.MARKER));
    }
}
