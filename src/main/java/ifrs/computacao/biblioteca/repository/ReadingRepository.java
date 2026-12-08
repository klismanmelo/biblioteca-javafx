package ifrs.computacao.biblioteca.repository;

import ifrs.computacao.biblioteca.models.Reading;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;

import java.util.List;
import java.util.function.Function;

public class ReadingRepository {

    private final EntityManagerFactory emf;

    public ReadingRepository(EntityManagerFactory emf) {
        this.emf = emf;
    }

    /** Leituras de um livro (mais recente primeiro), com livro e diário carregados. */
    public List<Reading> findByBook(Long bookId) {
        EntityManager em = emf.createEntityManager();

        try {
            return em.createQuery(
                    "SELECT DISTINCT r FROM Reading r " +
                            "JOIN FETCH r.book " +
                            "LEFT JOIN FETCH r.logs " +
                            "WHERE r.book.id = :bookId " +
                            "ORDER BY r.number DESC",
                    Reading.class)
                    .setParameter("bookId", bookId)
                    .getResultList();

        } finally {
            em.close();
        }
    }

    /**
     * Executa {@code work} dentro de uma transação e devolve o resultado.
     * Em caso de erro, desfaz tudo.
     */
    public <T> T inTransaction(Function<EntityManager, T> work) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction transaction = em.getTransaction();

        try {
            transaction.begin();
            T result = work.apply(em);
            transaction.commit();
            return result;

        } catch (RuntimeException e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;

        } finally {
            em.close();
        }
    }
}
