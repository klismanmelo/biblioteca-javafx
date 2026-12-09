package ifrs.computacao.biblioteca.repository;

import ifrs.computacao.biblioteca.models.AuthorBook;
import ifrs.computacao.biblioteca.models.Book;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public class AuthorBookRepository {

    private final EntityManagerFactory emf;

    public AuthorBookRepository(EntityManagerFactory emf) {
        this.emf = emf;
    }

    // LISTAR TODOS OS AUTORES (ordem alfabética)
    public List<AuthorBook> findAll() {

        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT a FROM AuthorBook a ORDER BY LOWER(a.name) ASC",
                    AuthorBook.class)
                    .getResultList();

        } finally {
            em.close();
        }
    }

    // LISTAR AUTORES JÁ COM OS LIVROS (para a tela de autores)
    public List<AuthorBook> findAllWithBooks() {

        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT DISTINCT a FROM AuthorBook a LEFT JOIN FETCH a.books " +
                            "ORDER BY LOWER(a.name) ASC",
                    AuthorBook.class)
                    .getResultList();

        } finally {
            em.close();
        }
    }

    // BUSCAR AUTOR POR ID
    public Optional<AuthorBook> findById(Long id) {

        EntityManager em = emf.createEntityManager();

        try {
            return Optional.ofNullable(em.find(AuthorBook.class, id));

        } finally {
            em.close();
        }
    }

    // VERIFICAR SE OUTRO AUTOR (diferente de ignoreId) JÁ USA ESSE NOME
    public boolean existsByNameExcept(String name, Long ignoreId) {

        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT COUNT(a) FROM AuthorBook a " +
                            "WHERE LOWER(a.name) = LOWER(:name) AND a.id <> :id",
                    Long.class)
                    .setParameter("name", name)
                    .setParameter("id", ignoreId == null ? -1L : ignoreId)
                    .getSingleResult() > 0;

        } finally {
            em.close();
        }
    }

    // EDITAR AUTOR
    public AuthorBook update(Long id, Consumer<AuthorBook> changes) {

        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            AuthorBook author = em.find(AuthorBook.class, id);
            if (author == null) {
                throw new IllegalArgumentException("Autor não encontrado.");
            }
            changes.accept(author);

            transaction.commit();
            return author;

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    // EXCLUIR AUTOR (só se não estiver em nenhum livro)
    public void deleteById(Long id) {

        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            AuthorBook author = em.find(AuthorBook.class, id);
            if (author == null) {
                throw new IllegalArgumentException("Autor não encontrado.");
            }

            int books = author.getBooks().size();
            if (books > 0) {
                throw new IllegalArgumentException("Este autor está em " + books
                        + (books == 1 ? " livro" : " livros")
                        + ". Remova-o dos livros antes de excluir.");
            }

            em.remove(author);
            transaction.commit();

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    // VERIFICAR SE JÁ EXISTE UM AUTOR COM ESSE NOME
    public boolean existsByName(String name) {

        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT COUNT(a) FROM AuthorBook a " +
                            "WHERE LOWER(a.name) = LOWER(:name)",
                    Long.class)
                    .setParameter("name", name)
                    .getSingleResult() > 0;

        } finally {
            em.close();
        }
    }

    // CADASTRAR AUTOR
    public AuthorBook save(AuthorBook author) {

        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();
            em.persist(author);
            transaction.commit();
            return author;

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    // ASSOCIAR AUTOR A UM LIVRO
    public void addAuthorToBook(Long bookId, Long authorId) {

        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            Book book = em.find(Book.class, bookId);
            AuthorBook author = em.find(AuthorBook.class, authorId);

            if (book == null) {
                throw new IllegalArgumentException(
                        "Livro não encontrado.");
            }

            if (author == null) {
                throw new IllegalArgumentException(
                        "Autor não encontrado.");
            }

            boolean alreadyAssociated = book.getAuthors()
                    .stream()
                    .anyMatch(a -> a.getId().equals(authorId));

            if (!alreadyAssociated) {
                book.getAuthors().add(author);
                author.getBooks().add(book);
            }

            transaction.commit();

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    // REMOVER AUTOR DE UM LIVRO
    public void removeAuthorFromBook(Long bookId, Long authorId) {

        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();

            Book book = em.find(Book.class, bookId);
            AuthorBook author = em.find(AuthorBook.class, authorId);

            if (book == null || author == null) {
                throw new IllegalArgumentException(
                        "Livro ou autor não encontrado.");
            }

            book.getAuthors().removeIf(
                    a -> a.getId().equals(authorId));

            author.getBooks().removeIf(
                    b -> b.getId().equals(bookId));

            transaction.commit();

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }

    // BUSCAR AUTORES DE UM LIVRO
    public List<AuthorBook> findAuthorsByBook(Long bookId) {

        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT a FROM Book b " +
                            "JOIN b.authors a " +
                            "WHERE b.id = :bookId " +
                            "ORDER BY a.name ASC",
                    AuthorBook.class)
                    .setParameter("bookId", bookId)
                    .getResultList();

        } finally {
            em.close();
        }
    }

    // BUSCAR LIVROS DE UM AUTOR
    public List<Book> findBooksByAuthor(Long authorId) {

        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT b FROM Book b " +
                            "JOIN b.authors a " +
                            "WHERE a.id = :authorId " +
                            "ORDER BY b.title ASC",
                    Book.class)
                    .setParameter("authorId", authorId)
                    .getResultList();

        } finally {
            em.close();
        }
    }
}
