package ifrs.computacao.biblioteca.bdConections;

import ifrs.computacao.biblioteca.service.ServiceFactory;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

public final class JpaUtil {

    private static final EntityManagerFactory FACTORY = Persistence
            .createEntityManagerFactory("bdConections_biblioteca");

    private JpaUtil() {
    }

    public static EntityManagerFactory getEntityManagerFactory() {
        return FACTORY;
    }

    public static EntityManager criarEntityManager() {
        return FACTORY.createEntityManager();
    }

    public static void fechar() {
        if (FACTORY.isOpen()) {
            FACTORY.close();
        }
    }

    /**
     * Força a inicialização do Hibernate e a primeira conexão com o banco.
     * Deve ser chamado em uma thread de fundo ao iniciar a aplicação.
     */
    public static void warmUp() {
        EntityManager em = FACTORY.createEntityManager();
        try {
            // Executa uma query simples para abrir a conexão e preparar o Hibernate
            em.createQuery("SELECT COUNT(b) FROM Book b", Long.class).getSingleResult();
        } finally {
            em.close();
        }

        // Garante os autores sugeridos no primeiro uso
        ServiceFactory.createAuthorService().seedInitialAuthors();
    }
}