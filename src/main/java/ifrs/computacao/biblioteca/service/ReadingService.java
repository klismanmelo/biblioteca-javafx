package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookStatus;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingLog;
import ifrs.computacao.biblioteca.models.ReadingStatus;
import ifrs.computacao.biblioteca.repository.ReadingRepository;

import jakarta.persistence.EntityManager;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Regras do diário de leitura: iniciar, marcar a página, pausar, retomar,
 * concluir e abandonar. O status do livro acompanha a leitura.
 */
public class ReadingService {

    public static final String FIELD_DATE = "date";
    public static final String FIELD_PAGE = "page";
    public static final String FIELD_MINUTES = "minutes";
    public static final String FIELD_COMMENT = "comment";
    public static final String FIELD_RATING = "rating";
    public static final String FIELD_REVIEW = "review";

    /** Limite de páginas quando o livro não tem o total cadastrado. */
    static final int MAX_PAGES_UNKNOWN_TOTAL = BookService.MAX_PAGES;
    static final int MAX_MINUTES = 24 * 60;

    /** Resultado de marcar uma página. */
    public record PageResult(ReadingLog log, boolean reachedLastPage) {
    }

    private final ReadingRepository repository;
    private final Clock clock;

    public ReadingService(ReadingRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    ReadingService(ReadingRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Leituras do livro, da mais recente para a mais antiga. */
    public List<Reading> listReadings(Long bookId) {
        return repository.findByBook(bookId);
    }

    /** Leitura em andamento + data do último marcador (para o painel). */
    public record OpenReading(Reading reading, LocalDate lastMark) {
    }

    /**
     * Leituras em andamento (lendo ou pausadas), com livro e autores
     * carregados. As lidas recentemente aparecem primeiro.
     */
    public List<OpenReading> listOpenReadings() {
        return repository.inTransaction(em -> {
            List<Reading> open = em.createQuery(
                    "SELECT DISTINCT r FROM Reading r " +
                            "JOIN FETCH r.book b " +
                            "LEFT JOIN FETCH b.authors " +
                            "WHERE r.status IN :open",
                    Reading.class)
                    .setParameter("open", List.of(ReadingStatus.READING, ReadingStatus.PAUSED))
                    .getResultList();

            Map<Long, LocalDate> lastMarks = new java.util.HashMap<>();
            em.createQuery("SELECT l.reading.id, MAX(l.date) FROM ReadingLog l GROUP BY l.reading.id",
                    Object[].class)
                    .getResultList()
                    .forEach(row -> lastMarks.put((Long) row[0], (LocalDate) row[1]));

            return open.stream()
                    .map(r -> new OpenReading(r, lastMarks.get(r.getId())))
                    .sorted(Comparator
                            .comparing((OpenReading o) -> o.reading().getStatus() == ReadingStatus.PAUSED)
                            .thenComparing(o -> o.lastMark() != null ? o.lastMark() : o.reading().getStartDate(),
                                    Comparator.reverseOrder()))
                    .toList();
        });
    }

    /** Leitura em andamento de cada livro (chave: id do livro). */
    public Map<Long, Reading> openReadingsByBook() {
        return repository.inTransaction(em -> {
            Map<Long, Reading> result = new java.util.HashMap<>();
            em.createQuery("SELECT r FROM Reading r JOIN FETCH r.book WHERE r.status IN :open",
                    Reading.class)
                    .setParameter("open", List.of(ReadingStatus.READING, ReadingStatus.PAUSED))
                    .getResultList()
                    .forEach(r -> result.put(r.getBook().getId(), r));
            return result;
        });
    }

    // ---------------------------------------------------------------
    // INICIAR
    // ---------------------------------------------------------------

    public Reading startReading(Long bookId, LocalDate startDate) {
        Map<String, String> errors = new LinkedHashMap<>();
        checkDate(errors, startDate, null, "início");
        throwIfAny(errors);

        return repository.inTransaction(em -> {
            Book book = em.find(Book.class, bookId);
            if (book == null) {
                throw new IllegalArgumentException("Livro não encontrado.");
            }

            List<Reading> readings = readingsOf(em, bookId);
            if (readings.stream().anyMatch(r -> r.getStatus().isOpen())) {
                throw new IllegalArgumentException(
                        "Este livro já tem uma leitura em andamento. Conclua ou abandone a atual primeiro.");
            }

            int next = readings.stream().mapToInt(Reading::getNumber).max().orElse(0) + 1;

            Reading reading = new Reading();
            reading.setBook(book);
            reading.setNumber(next);
            reading.setStartDate(startDate);
            reading.setStatus(ReadingStatus.READING);
            reading.setCurrentPage(0);
            em.persist(reading);

            book.setStatus(BookStatus.READING);
            return reading;
        });
    }

    // ---------------------------------------------------------------
    // MARCADOR DE PÁGINA
    // ---------------------------------------------------------------

    /**
     * Registra no diário em que página o marcador está.
     *
     * @throws ValidationException se algum campo for inválido
     */
    public PageResult registerPage(Long readingId, LocalDate date, String pageText,
            String minutesText, String comment) {

        return repository.inTransaction(em -> {
            Reading reading = findOpenReading(em, readingId);
            Integer total = reading.getBook().getTotalPages();

            Map<String, String> errors = new LinkedHashMap<>();
            checkDate(errors, date, reading.getStartDate(), "do registro");

            Integer page = parse(pageText);
            int maxPage = total != null && total > 0 ? total : MAX_PAGES_UNKNOWN_TOTAL;
            if (page == null) {
                errors.put(FIELD_PAGE, "Informe a página do marcador.");
            } else if (page < 0 || page > maxPage) {
                errors.put(FIELD_PAGE, total != null && total > 0
                        ? "A página deve estar entre 0 e " + total + " (total do livro)."
                        : "A página deve estar entre 0 e " + maxPage + ".");
            }

            Integer minutes = parse(minutesText);
            if (minutesText != null && !minutesText.isBlank()
                    && (minutes == null || minutes < 1 || minutes > MAX_MINUTES)) {
                errors.put(FIELD_MINUTES, "Minutos deve ser um número entre 1 e " + MAX_MINUTES + ".");
            }

            String cleanComment = clean(comment);
            if (cleanComment != null && cleanComment.length() > ReadingLog.MAX_COMMENT) {
                errors.put(FIELD_COMMENT, "O comentário pode ter no máximo "
                        + ReadingLog.MAX_COMMENT + " caracteres.");
            }
            throwIfAny(errors);

            ReadingLog log = new ReadingLog();
            log.setReading(reading);
            log.setDate(date);
            log.setPage(page);
            log.setMinutes(minutes);
            log.setComment(cleanComment);
            reading.getLogs().add(log);
            em.persist(log);

            recalculate(reading);

            // Registrar página numa leitura pausada a retoma
            if (reading.getStatus() == ReadingStatus.PAUSED) {
                reading.setStatus(ReadingStatus.READING);
                reading.getBook().setStatus(BookStatus.READING);
            }

            boolean reachedEnd = total != null && total > 0 && reading.getCurrentPage() >= total;
            return new PageResult(log, reachedEnd);
        });
    }

    /** Apaga um registro do diário (para corrigir um engano). */
    public void deleteLog(Long logId) {
        repository.inTransaction(em -> {
            ReadingLog log = em.find(ReadingLog.class, logId);
            if (log == null) {
                return null;
            }
            Reading reading = log.getReading();
            reading.getLogs().remove(log);
            em.remove(log);
            recalculate(reading);
            return null;
        });
    }

    /**
     * Recalcula as páginas lidas de cada registro e o marcador atual
     * (a página do registro mais recente).
     */
    private void recalculate(Reading reading) {
        List<ReadingLog> logs = reading.getLogs().stream()
                .sorted(Comparator.comparing(ReadingLog::getDate)
                        .thenComparing(l -> l.getId() == null ? Long.MAX_VALUE : l.getId()))
                .toList();

        int previous = 0;
        for (ReadingLog log : logs) {
            log.setPagesRead(Math.max(0, log.getPage() - previous));
            previous = log.getPage();
        }

        if (reading.getStatus() != ReadingStatus.COMPLETED) {
            reading.setCurrentPage(previous);
        }
    }

    // ---------------------------------------------------------------
    // PAUSAR, RETOMAR, CONCLUIR, ABANDONAR
    // ---------------------------------------------------------------

    public void pause(Long readingId) {
        changeOpenStatus(readingId, ReadingStatus.READING, ReadingStatus.PAUSED, BookStatus.PAUSED,
                "Só é possível pausar uma leitura em andamento.");
    }

    public void resume(Long readingId) {
        changeOpenStatus(readingId, ReadingStatus.PAUSED, ReadingStatus.READING, BookStatus.READING,
                "Só é possível retomar uma leitura pausada.");
    }

    private void changeOpenStatus(Long readingId, ReadingStatus from, ReadingStatus to,
            BookStatus bookStatus, String error) {
        repository.inTransaction(em -> {
            Reading reading = findOpenReading(em, readingId);
            if (reading.getStatus() != from) {
                throw new IllegalArgumentException(error);
            }
            reading.setStatus(to);
            reading.getBook().setStatus(bookStatus);
            return null;
        });
    }

    /**
     * Conclui a leitura. O marcador vai para a última página e a avaliação
     * também passa a valer para o livro.
     */
    public void finish(Long readingId, LocalDate endDate, Integer rating, String review) {
        repository.inTransaction(em -> {
            Reading reading = findOpenReading(em, readingId);

            Map<String, String> errors = new LinkedHashMap<>();
            checkDate(errors, endDate, reading.getStartDate(), "de conclusão");
            if (rating != null && (rating < 1 || rating > 5)) {
                errors.put(FIELD_RATING, "A avaliação deve ser de 1 a 5 estrelas.");
            }
            String cleanReview = checkReview(errors, review);
            throwIfAny(errors);

            Book book = reading.getBook();
            reading.setStatus(ReadingStatus.COMPLETED);
            reading.setEndDate(endDate);
            reading.setRating(rating);
            reading.setReview(cleanReview);
            if (book.getTotalPages() != null && book.getTotalPages() > 0) {
                reading.setCurrentPage(book.getTotalPages());
            }

            book.setStatus(BookStatus.COMPLETED);
            if (rating != null) {
                book.setRating(rating);
            }
            return null;
        });
    }

    /** Abandona a leitura (o marcador fica onde parou). */
    public void abandon(Long readingId, LocalDate endDate, String review) {
        repository.inTransaction(em -> {
            Reading reading = findOpenReading(em, readingId);

            Map<String, String> errors = new LinkedHashMap<>();
            checkDate(errors, endDate, reading.getStartDate(), "do abandono");
            String cleanReview = checkReview(errors, review);
            throwIfAny(errors);

            reading.setStatus(ReadingStatus.ABANDONED);
            reading.setEndDate(endDate);
            reading.setReview(cleanReview);
            reading.getBook().setStatus(BookStatus.ABANDONED);
            return null;
        });
    }

    /**
     * Exclui uma leitura inteira (com o diário). Se era a leitura em
     * andamento, o livro volta para "Quero ler".
     */
    public void deleteReading(Long readingId) {
        repository.inTransaction(em -> {
            Reading reading = em.find(Reading.class, readingId);
            if (reading == null) {
                return null;
            }
            if (reading.getStatus().isOpen()) {
                reading.getBook().setStatus(BookStatus.TO_READ);
            }
            // Anotações e citações continuam no livro, só perdem a ligação
            em.createQuery("UPDATE Note n SET n.reading = null WHERE n.reading.id = :id")
                    .setParameter("id", readingId)
                    .executeUpdate();
            em.createQuery("UPDATE Quote q SET q.reading = null WHERE q.reading.id = :id")
                    .setParameter("id", readingId)
                    .executeUpdate();
            em.remove(reading);
            return null;
        });
    }

    // ---------------------------------------------------------------
    // AUXILIARES
    // ---------------------------------------------------------------

    private List<Reading> readingsOf(EntityManager em, Long bookId) {
        return em.createQuery("SELECT r FROM Reading r WHERE r.book.id = :bookId", Reading.class)
                .setParameter("bookId", bookId)
                .getResultList();
    }

    private Reading findOpenReading(EntityManager em, Long readingId) {
        Reading reading = em.find(Reading.class, readingId);
        if (reading == null) {
            throw new IllegalArgumentException("Leitura não encontrada.");
        }
        if (!reading.getStatus().isOpen()) {
            throw new IllegalArgumentException("Esta leitura já foi encerrada.");
        }
        return reading;
    }

    private void checkDate(Map<String, String> errors, LocalDate date, LocalDate notBefore,
            String name) {
        if (date == null) {
            errors.put(FIELD_DATE, "Informe a data " + name + ".");
        } else if (date.isAfter(today())) {
            errors.put(FIELD_DATE, "A data " + name + " não pode estar no futuro.");
        } else if (notBefore != null && date.isBefore(notBefore)) {
            errors.put(FIELD_DATE, "A data " + name + " não pode ser antes do início da leitura ("
                    + Dates.format(notBefore) + ").");
        }
    }

    private String checkReview(Map<String, String> errors, String review) {
        String clean = clean(review);
        if (clean != null && clean.length() > Reading.MAX_REVIEW) {
            errors.put(FIELD_REVIEW, "A resenha pode ter no máximo " + Reading.MAX_REVIEW + " caracteres.");
        }
        return clean;
    }

    private static void throwIfAny(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    private static Integer parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String clean(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
