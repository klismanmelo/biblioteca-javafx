package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookPriority;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingLog;
import ifrs.computacao.biblioteca.models.ReadingStatus;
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

class ReadingServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 20);

    private Path dbFile;
    private EntityManagerFactory emf;
    private BookService books;
    private ReadingService readings;
    private Long bookId;

    @BeforeEach
    void setUp() throws Exception {
        dbFile = Files.createTempFile("biblioteca-reading", ".db");
        emf = Persistence.createEntityManagerFactory("bdConections_biblioteca",
                Map.of("jakarta.persistence.jdbc.url", "jdbc:sqlite:" + dbFile,
                        "hibernate.show_sql", "false"));
        books = new BookService(new BookRepository(emf));
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        readings = new ReadingService(new ReadingRepository(emf), clock);

        bookId = books.registerBook(new BookInput("Dom Casmurro", null, List.of("Machado de Assis"),
                null, null, null, null, "256", "1899", BookStatus.TO_READ, BookPriority.MEDIUM,
                null, null, null, null)).getId();
    }

    @AfterEach
    void tearDown() throws Exception {
        emf.close();
        Files.deleteIfExists(dbFile);
    }

    private Reading current() {
        return readings.listReadings(bookId).get(0);
    }

    private BookStatus bookStatus() {
        return books.findBook(bookId).orElseThrow().getStatus();
    }

    @Test
    void fluxoCompletoDeUmaLeitura() {
        Reading reading = readings.startReading(bookId, TODAY.minusDays(5));
        assertEquals(1, reading.getNumber());
        assertEquals(BookStatus.READING, bookStatus());

        readings.registerPage(reading.getId(), TODAY.minusDays(4), "25", "30", "Começo ótimo");
        readings.registerPage(reading.getId(), TODAY.minusDays(3), "60", null, null);
        assertEquals(60, current().getCurrentPage());

        List<ReadingLog> logs = current().getLogs();
        assertEquals(List.of(25, 35), logs.stream().map(ReadingLog::getPagesRead).toList());

        readings.pause(reading.getId());
        assertEquals(BookStatus.PAUSED, bookStatus());

        // Marcar página numa leitura pausada retoma a leitura
        ReadingService.PageResult result = readings.registerPage(reading.getId(), TODAY, "256", null, null);
        assertTrue(result.reachedLastPage());
        assertEquals(ReadingStatus.READING, current().getStatus());

        readings.finish(reading.getId(), TODAY, 5, "Releria.");
        Reading done = current();
        assertEquals(ReadingStatus.COMPLETED, done.getStatus());
        assertEquals(TODAY, done.getEndDate());
        assertEquals(BookStatus.COMPLETED, bookStatus());
        assertEquals(5, books.findBook(bookId).orElseThrow().getRating());

        // Releitura ganha o número 2
        assertEquals(2, readings.startReading(bookId, TODAY).getNumber());
    }

    @Test
    void naoPermiteDuasLeiturasEmAndamento() {
        readings.startReading(bookId, TODAY);
        assertThrows(IllegalArgumentException.class, () -> readings.startReading(bookId, TODAY));
    }

    @Test
    void validaDataEPagina() {
        Reading reading = readings.startReading(bookId, TODAY.minusDays(2));

        ValidationException e = assertThrows(ValidationException.class,
                () -> readings.registerPage(reading.getId(), TODAY.minusDays(3), "300", "0", null));
        assertTrue(e.getErrors().containsKey(ReadingService.FIELD_DATE));
        assertTrue(e.getErrors().containsKey(ReadingService.FIELD_PAGE));
        assertTrue(e.getErrors().containsKey(ReadingService.FIELD_MINUTES));

        assertThrows(ValidationException.class,
                () -> readings.startReading(bookId, TODAY.plusDays(1)));
        assertThrows(ValidationException.class,
                () -> readings.finish(reading.getId(), TODAY.minusDays(5), null, null));
    }

    @Test
    void apagarRegistroRecalculaOMarcador() {
        Reading reading = readings.startReading(bookId, TODAY.minusDays(3));
        readings.registerPage(reading.getId(), TODAY.minusDays(2), "40", null, null);
        ReadingLog last = readings.registerPage(reading.getId(), TODAY, "90", null, null).log();

        readings.deleteLog(last.getId());
        assertEquals(40, current().getCurrentPage());
        assertEquals(1, current().getLogs().size());
    }

    @Test
    void abandonarEExcluirLeitura() {
        Reading reading = readings.startReading(bookId, TODAY);
        readings.abandon(reading.getId(), TODAY, "Não era o momento.");
        assertEquals(BookStatus.ABANDONED, bookStatus());
        assertThrows(IllegalArgumentException.class,
                () -> readings.registerPage(reading.getId(), TODAY, "10", null, null));

        Reading second = readings.startReading(bookId, TODAY);
        readings.deleteReading(second.getId());
        assertEquals(1, readings.listReadings(bookId).size());
        assertEquals(BookStatus.TO_READ, bookStatus());
    }

    @Test
    void excluirLivroApagaAsLeituras() {
        Reading reading = readings.startReading(bookId, TODAY);
        readings.registerPage(reading.getId(), TODAY, "10", null, null);

        books.deleteBook(bookId);
        assertTrue(readings.listReadings(bookId).isEmpty());
    }
}
