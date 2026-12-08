package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.models.Note;
import ifrs.computacao.biblioteca.models.Quote;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.repository.BookRepository;
import ifrs.computacao.biblioteca.repository.ReadingRepository;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JournalAndYearTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 20);

    private Path dbFile;
    private EntityManagerFactory emf;
    private BookService books;
    private ReadingService readings;
    private JournalService journal;
    private YearService years;

    @BeforeEach
    void setUp() throws Exception {
        dbFile = Files.createTempFile("biblioteca-journal", ".db");
        emf = Persistence.createEntityManagerFactory("bdConections_biblioteca",
                Map.of("jakarta.persistence.jdbc.url", "jdbc:sqlite:" + dbFile,
                        "hibernate.show_sql", "false"));
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        ReadingRepository repo = new ReadingRepository(emf);
        books = new BookService(new BookRepository(emf));
        readings = new ReadingService(repo, clock);
        journal = new JournalService(repo, clock);
        years = new YearService(repo, clock);
    }

    @AfterEach
    void tearDown() throws Exception {
        emf.close();
        Files.deleteIfExists(dbFile);
    }

    private Long book(String title, String pages) {
        return books.registerBook(new BookInput(title, null, List.of(), null, null, null, null,
                pages, null, BookStatus.TO_READ, BookPriority.MEDIUM, null, null, null, null)).getId();
    }

    @Test
    void anotacoesECitacoes() {
        Long id = book("Dom Casmurro", "256");
        Reading reading = readings.startReading(id, TODAY);

        Note note = journal.saveNote(null, id, "45", "Sobre a narrativa", "Memória e narrador.");
        assertEquals(reading.getId(), journal.listNotes(id).get(0).getReading().getId());

        journal.saveNote(note.getId(), id, "46", null, "Texto editado");
        assertEquals("Texto editado", journal.listNotes(id).get(0).getText());

        ValidationException e = assertThrows(ValidationException.class,
                () -> journal.saveNote(null, id, "999", null, " "));
        assertTrue(e.getErrors().containsKey(JournalService.FIELD_PAGE));
        assertTrue(e.getErrors().containsKey(JournalService.FIELD_TEXT));

        Quote q1 = journal.saveQuote(null, id, "2", "Não consultes dicionários.", true);
        Quote q2 = journal.saveQuote(null, id, "112", "A vida é cheia de obrigações.", false);
        journal.toggleFavorite(q2.getId());

        // Só pode haver uma favorita
        assertEquals(q2.getId(), journal.favoriteQuote(id).orElseThrow().getId());
        assertEquals(1, journal.listQuotes(id).stream().filter(Quote::isFavorite).count());

        // Excluir a leitura mantém notas e citações
        readings.deleteReading(reading.getId());
        assertEquals(1, journal.listNotes(id).size());
        assertNull(journal.listNotes(id).get(0).getReading());

        journal.deleteQuote(q1.getId());
        assertEquals(1, journal.listQuotes(id).size());

        // Excluir o livro apaga tudo
        books.deleteBook(id);
        assertTrue(journal.listNotes(id).isEmpty());
        assertTrue(journal.listQuotes(id).isEmpty());
    }

    @Test
    void resumoDoAno() {
        Long a = book("Livro A", "300");
        Long b = book("Livro B", "200");
        Long c = book("Livro C", "100");

        // A: começou em março, diário em março e abril, concluído em abril
        Reading ra = readings.startReading(a, LocalDate.of(2026, 3, 1));
        readings.registerPage(ra.getId(), LocalDate.of(2026, 3, 10), "100", "60", null);
        readings.registerPage(ra.getId(), LocalDate.of(2026, 4, 2), "250", "30", null);
        readings.finish(ra.getId(), LocalDate.of(2026, 4, 5), 4, null);

        // B: concluído em maio sem diário (conta o livro todo)
        Reading rb = readings.startReading(b, LocalDate.of(2026, 5, 1));
        readings.finish(rb.getId(), LocalDate.of(2026, 5, 20), 2, null);

        // C: em andamento
        Reading rc = readings.startReading(c, LocalDate.of(2026, 6, 1));
        readings.registerPage(rc.getId(), LocalDate.of(2026, 6, 2), "30", null, null);

        years.setGoal(2026, "12");
        YearService.YearSummary s = years.summary(2026);

        assertEquals(2, s.completed().size());
        assertEquals(100, s.pagesPerMonth()[2]);       // março
        assertEquals(150 + 50, s.pagesPerMonth()[3]);  // abril: diário + o que faltava
        assertEquals(200, s.pagesPerMonth()[4]);       // maio: livro todo
        assertEquals(30, s.pagesPerMonth()[5]);        // junho
        assertEquals(530, s.pagesRead());
        assertEquals(1, s.booksPerMonth()[3]);
        assertEquals(1, s.inProgress());
        assertEquals(3.0, s.averageRating());
        assertEquals(12, s.goal());
        assertEquals(2 / 12.0, s.goalProgress(), 0.0001);
        assertEquals(90, s.minutesRead());
        assertEquals(3, s.daysRead());

        assertThrows(ValidationException.class, () -> years.setGoal(2026, "0"));
        years.setGoal(2026, "");
        assertNull(years.summary(2026).goal());

        assertEquals(List.of(2026), years.availableYears());
        assertEquals(1, readings.listOpenReadings().size());
        assertTrue(readings.openReadingsByBook().containsKey(c));
    }
}
