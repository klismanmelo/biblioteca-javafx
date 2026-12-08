package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.bdConections.JpaUtil;
import ifrs.computacao.biblioteca.repository.AuthorBookRepository;
import ifrs.computacao.biblioteca.repository.BookRepository;
import ifrs.computacao.biblioteca.repository.ReadingRepository;

public class ServiceFactory {

    private ServiceFactory() {
    }

    public static BookService createBookService() {

        BookRepository repository = new BookRepository(
                JpaUtil.getEntityManagerFactory());

        return new BookService(repository);
    }

    public static ReadingService createReadingService() {

        ReadingRepository repository = new ReadingRepository(
                JpaUtil.getEntityManagerFactory());

        return new ReadingService(repository);
    }

    public static JournalService createJournalService() {
        return new JournalService(new ReadingRepository(JpaUtil.getEntityManagerFactory()));
    }

    public static YearService createYearService() {
        return new YearService(new ReadingRepository(JpaUtil.getEntityManagerFactory()));
    }

    public static AuthorService createAuthorService() {

        AuthorBookRepository repository = new AuthorBookRepository(
                JpaUtil.getEntityManagerFactory());

        return new AuthorService(repository);
    }
}
