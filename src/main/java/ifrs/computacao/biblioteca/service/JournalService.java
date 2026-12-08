package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.Note;
import ifrs.computacao.biblioteca.models.Quote;
import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingStatus;
import ifrs.computacao.biblioteca.repository.ReadingRepository;

import jakarta.persistence.EntityManager;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Anotações e citações de um livro. Ao criar, elas ficam ligadas à leitura
 * em andamento (se houver), para saber em qual leitura foram feitas.
 */
public class JournalService {

    public static final String FIELD_PAGE = "page";
    public static final String FIELD_TITLE = "title";
    public static final String FIELD_TEXT = "text";

    private final ReadingRepository repository;
    private final Clock clock;

    public JournalService(ReadingRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    JournalService(ReadingRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    // ---------------------------------------------------------------
    // CONSULTAS
    // ---------------------------------------------------------------

    /** Anotações do livro, da mais recente para a mais antiga. */
    public List<Note> listNotes(Long bookId) {
        return repository.inTransaction(em -> em.createQuery(
                "SELECT n FROM Note n LEFT JOIN FETCH n.reading " +
                        "WHERE n.book.id = :bookId ORDER BY n.date DESC, n.id DESC", Note.class)
                .setParameter("bookId", bookId)
                .getResultList());
    }

    /** Citações do livro: a favorita primeiro, depois as mais recentes. */
    public List<Quote> listQuotes(Long bookId) {
        return repository.inTransaction(em -> em.createQuery(
                "SELECT q FROM Quote q LEFT JOIN FETCH q.reading " +
                        "WHERE q.book.id = :bookId " +
                        "ORDER BY q.favorite DESC, q.date DESC, q.id DESC", Quote.class)
                .setParameter("bookId", bookId)
                .getResultList());
    }

    // ---------------------------------------------------------------
    // ANOTAÇÕES
    // ---------------------------------------------------------------

    /**
     * Cria (noteId null) ou altera uma anotação.
     *
     * @throws ValidationException se algum campo for inválido
     */
    public Note saveNote(Long noteId, Long bookId, String pageText, String title, String text) {
        return repository.inTransaction(em -> {
            Book book = findBook(em, bookId);

            Map<String, String> errors = new LinkedHashMap<>();
            Integer page = checkPage(errors, book, pageText);
            String cleanTitle = clean(title);
            if (cleanTitle != null && cleanTitle.length() > Note.MAX_TITLE) {
                errors.put(FIELD_TITLE, "O título pode ter no máximo " + Note.MAX_TITLE + " caracteres.");
            }
            String cleanText = checkText(errors, text, Note.MAX_TEXT, "a anotação");
            throwIfAny(errors);

            Note note;
            if (noteId == null) {
                note = new Note();
                note.setBook(book);
                note.setReading(openReading(em, bookId));
                note.setDate(LocalDate.now(clock));
            } else {
                note = em.find(Note.class, noteId);
                if (note == null) {
                    throw new IllegalArgumentException("Anotação não encontrada.");
                }
            }
            note.setPage(page);
            note.setTitle(cleanTitle);
            note.setText(cleanText);
            if (note.getId() == null) {
                em.persist(note);
            }
            return note;
        });
    }

    public void deleteNote(Long noteId) {
        repository.inTransaction(em -> {
            Note note = em.find(Note.class, noteId);
            if (note != null) {
                em.remove(note);
            }
            return null;
        });
    }

    // ---------------------------------------------------------------
    // CITAÇÕES
    // ---------------------------------------------------------------

    /**
     * Cria (quoteId null) ou altera uma citação. Marcar como favorita
     * desmarca a favorita anterior do mesmo livro.
     *
     * @throws ValidationException se algum campo for inválido
     */
    public Quote saveQuote(Long quoteId, Long bookId, String pageText, String text, boolean favorite) {
        return repository.inTransaction(em -> {
            Book book = findBook(em, bookId);

            Map<String, String> errors = new LinkedHashMap<>();
            Integer page = checkPage(errors, book, pageText);
            String cleanText = checkText(errors, text, Quote.MAX_TEXT, "a citação");
            throwIfAny(errors);

            Quote quote;
            if (quoteId == null) {
                quote = new Quote();
                quote.setBook(book);
                quote.setReading(openReading(em, bookId));
                quote.setDate(LocalDate.now(clock));
            } else {
                quote = em.find(Quote.class, quoteId);
                if (quote == null) {
                    throw new IllegalArgumentException("Citação não encontrada.");
                }
            }
            quote.setPage(page);
            quote.setText(cleanText);
            if (quote.getId() == null) {
                em.persist(quote);
            }
            setFavorite(em, quote, favorite);
            return quote;
        });
    }

    /** Liga/desliga a citação como favorita do livro. */
    public void toggleFavorite(Long quoteId) {
        repository.inTransaction(em -> {
            Quote quote = em.find(Quote.class, quoteId);
            if (quote == null) {
                throw new IllegalArgumentException("Citação não encontrada.");
            }
            setFavorite(em, quote, !quote.isFavorite());
            return null;
        });
    }

    public void deleteQuote(Long quoteId) {
        repository.inTransaction(em -> {
            Quote quote = em.find(Quote.class, quoteId);
            if (quote != null) {
                em.remove(quote);
            }
            return null;
        });
    }

    /** Citação favorita do livro, se houver. */
    public Optional<Quote> favoriteQuote(Long bookId) {
        return listQuotes(bookId).stream().filter(Quote::isFavorite).findFirst();
    }

    private void setFavorite(EntityManager em, Quote quote, boolean favorite) {
        if (favorite) {
            em.createQuery("UPDATE Quote q SET q.favorite = false " +
                    "WHERE q.book.id = :bookId AND q.id <> :id")
                    .setParameter("bookId", quote.getBook().getId())
                    .setParameter("id", quote.getId())
                    .executeUpdate();
        }
        quote.setFavorite(favorite);
    }

    // ---------------------------------------------------------------
    // AUXILIARES
    // ---------------------------------------------------------------

    private Book findBook(EntityManager em, Long bookId) {
        Book book = em.find(Book.class, bookId);
        if (book == null) {
            throw new IllegalArgumentException("Livro não encontrado.");
        }
        return book;
    }

    private Reading openReading(EntityManager em, Long bookId) {
        return em.createQuery("SELECT r FROM Reading r WHERE r.book.id = :bookId " +
                "AND r.status IN :open", Reading.class)
                .setParameter("bookId", bookId)
                .setParameter("open", List.of(ReadingStatus.READING, ReadingStatus.PAUSED))
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    private Integer checkPage(Map<String, String> errors, Book book, String pageText) {
        String text = clean(pageText);
        if (text == null) {
            return null;
        }
        Integer total = book.getTotalPages();
        int max = total != null && total > 0 ? total : BookService.MAX_PAGES;
        try {
            int page = Integer.parseInt(text);
            if (page >= 1 && page <= max) {
                return page;
            }
        } catch (NumberFormatException ignored) {
            // cai na mensagem abaixo
        }
        errors.put(FIELD_PAGE, "A página deve estar entre 1 e " + max + ".");
        return null;
    }

    private String checkText(Map<String, String> errors, String text, int max, String name) {
        String clean = clean(text);
        if (clean == null) {
            errors.put(FIELD_TEXT, "Escreva " + name + ".");
        } else if (clean.length() > max) {
            errors.put(FIELD_TEXT, "O texto pode ter no máximo " + max + " caracteres.");
        }
        return clean;
    }

    private static void throwIfAny(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    private static String clean(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
