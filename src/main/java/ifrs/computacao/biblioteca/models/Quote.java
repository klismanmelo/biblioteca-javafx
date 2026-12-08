package ifrs.computacao.biblioteca.models;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Trecho marcante de um livro. Uma citação por livro pode ser a favorita. */
@Entity
@Table(name = "quotes")
public class Quote {

    public static final int MAX_TEXT = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    /** Leitura em andamento quando a citação foi salva (pode ser nula). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reading_id")
    private Reading reading;

    private Integer page;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    @Column(nullable = false)
    private boolean favorite;

    @Column(nullable = false)
    private LocalDate date;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    private void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Book getBook() { return book; }
    public void setBook(Book book) { this.book = book; }
    public Reading getReading() { return reading; }
    public void setReading(Reading reading) { this.reading = reading; }
    public Integer getPage() { return page; }
    public void setPage(Integer page) { this.page = page; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public boolean isFavorite() { return favorite; }
    public void setFavorite(boolean favorite) { this.favorite = favorite; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
