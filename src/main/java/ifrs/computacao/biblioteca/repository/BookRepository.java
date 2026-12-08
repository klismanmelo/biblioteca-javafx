package ifrs.computacao.biblioteca.repository;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;
import ifrs.computacao.biblioteca.models.BookStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class BookRepository {

    private final EntityManagerFactory emf;

    public BookRepository(EntityManagerFactory emf) {
        this.emf = emf;
    }

    // CADASTRAR LIVRO COM AUTORES
    public Book save(Book book, List<String> authorNames) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            book.setAuthors(resolveAuthors(em, authorNames));
            em.persist(book);

            transaction.commit();

            return book;

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    /**
     * Atualiza os dados de um livro existente, copiando os campos de
     * {@code data} e substituindo a lista de autores.
     */
    public Book update(Long id, Book data, List<String> authorNames) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            Book book = em.find(Book.class, id);

            if (book == null) {
                throw new IllegalArgumentException("Livro não encontrado.");
            }

            book.setTitle(data.getTitle());
            book.setSubtitle(data.getSubtitle());
            book.setPublisher(data.getPublisher());
            book.setIsbn(data.getIsbn());
            book.setGenre(data.getGenre());
            book.setLanguage(data.getLanguage());
            book.setTotalPages(data.getTotalPages());
            book.setPublicationYear(data.getPublicationYear());
            book.setDescription(data.getDescription());
            book.setCoverUrl(data.getCoverUrl());
            book.setStatus(data.getStatus());
            book.setPriority(data.getPriority());
            book.setTags(data.getTags());
            book.setRating(data.getRating());

            book.getAuthors().clear();
            book.getAuthors().addAll(resolveAuthors(em, authorNames));

            transaction.commit();

            // Garante que os autores estejam carregados antes de fechar o EM
            book.getAuthors().size();
            return book;

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    /** Busca autores pelo nome (sem diferenciar maiúsculas) ou cria novos. */
    private List<AuthorBook> resolveAuthors(EntityManager em, List<String> authorNames) {
        List<AuthorBook> authors = new ArrayList<>();

        for (String name : authorNames) {

            List<AuthorBook> found = em.createQuery(
                    "SELECT a FROM AuthorBook a " +
                            "WHERE LOWER(a.name) = LOWER(:name)",
                    AuthorBook.class)
                    .setParameter("name", name)
                    .setMaxResults(1)
                    .getResultList();

            AuthorBook author;

            if (found.isEmpty()) {
                author = new AuthorBook(name, null, null);
                em.persist(author);
            } else {
                author = found.get(0);
            }

            authors.add(author);
        }

        return authors;
    }

    // BUSCAR LIVRO POR ID (já com os autores carregados)
    public Optional<Book> findById(Long id) {
        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT DISTINCT b FROM Book b " +
                            "LEFT JOIN FETCH b.authors " +
                            "WHERE b.id = :id",
                    Book.class)
                    .setParameter("id", id)
                    .getResultStream()
                    .findFirst();

        } finally {
            em.close();
        }
    }

    // LISTAR TODOS OS LIVROS
    public List<Book> findAll() {
        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT DISTINCT b FROM Book b " +
                            "LEFT JOIN FETCH b.authors " +
                            "ORDER BY b.title ASC",
                    Book.class).getResultList();

        } finally {
            em.close();
        }
    }

    // PESQUISAR POR TÍTULO
    public List<Book> findByTitle(String title) {
        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT DISTINCT b FROM Book b " +
                            "LEFT JOIN FETCH b.authors " +
                            "WHERE LOWER(b.title) LIKE LOWER(:title) " +
                            "ORDER BY b.title ASC",
                    Book.class)
                    .setParameter("title", "%" + title + "%")
                    .getResultList();

        } finally {
            em.close();
        }
    }

    // BUSCAR POR STATUS
    public List<Book> findByStatus(BookStatus status) {
        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT DISTINCT b FROM Book b " +
                            "LEFT JOIN FETCH b.authors " +
                            "WHERE b.status = :status " +
                            "ORDER BY b.title ASC",
                    Book.class)
                    .setParameter("status", status)
                    .getResultList();

        } finally {
            em.close();
        }
    }

    // BUSCAR POR ISBN
    public Optional<Book> findByIsbn(String isbn) {
        EntityManager em = emf.createEntityManager();

        try {
            List<Book> books = em.createQuery(
                    "SELECT b FROM Book b WHERE b.isbn = :isbn",
                    Book.class)
                    .setParameter("isbn", isbn)
                    .setMaxResults(1)
                    .getResultList();

            return books.stream().findFirst();

        } finally {
            em.close();
        }
    }

    /**
     * Exclui o livro (as ligações com autores saem junto; os autores ficam).
     *
     * @return o livro excluído, ou vazio se ele não existia
     */
    public Optional<Book> deleteById(Long id) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            Book book = em.find(Book.class, id);

            if (book != null) {
                // Anotações, citações, leituras e diário do livro saem junto
                em.createQuery("DELETE FROM Note n WHERE n.book.id = :id")
                        .setParameter("id", id)
                        .executeUpdate();
                em.createQuery("DELETE FROM Quote q WHERE q.book.id = :id")
                        .setParameter("id", id)
                        .executeUpdate();
                em.createQuery("DELETE FROM ReadingLog l WHERE l.reading.id IN "
                        + "(SELECT r.id FROM Reading r WHERE r.book.id = :id)")
                        .setParameter("id", id)
                        .executeUpdate();
                em.createQuery("DELETE FROM Reading r WHERE r.book.id = :id")
                        .setParameter("id", id)
                        .executeUpdate();

                book.getAuthors().clear();
                em.remove(book);
            }

            transaction.commit();

            return Optional.ofNullable(book);

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    // CONTAR LIVROS CADASTRADOS
    public Long count() {
        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT COUNT(b) FROM Book b",
                    Long.class).getSingleResult();

        } finally {
            em.close();
        }
    }
}
