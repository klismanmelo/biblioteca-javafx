package ifrs.computacao.biblioteca.service;

import ifrs.computacao.biblioteca.models.Reading;
import ifrs.computacao.biblioteca.models.ReadingGoal;
import ifrs.computacao.biblioteca.models.ReadingLog;
import ifrs.computacao.biblioteca.models.ReadingStatus;
import ifrs.computacao.biblioteca.repository.ReadingRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Números do ano de leitura. Uma leitura conta no ano em que foi
 * concluída; páginas contam no dia em que foram marcadas no diário.
 */
public class YearService {

    public static final int MAX_GOAL = 1000;

    /** Resumo de um ano. Os arrays por mês têm 12 posições (jan = 0). */
    public record YearSummary(
            int year,
            List<Reading> completed,
            int pagesRead,
            int daysRead,
            int minutesRead,
            int[] pagesPerMonth,
            int[] booksPerMonth,
            Integer goal,
            int abandoned,
            int inProgress,
            Double averageRating) {

        /** Progresso da meta (0 a 1), ou null sem meta. */
        public Double goalProgress() {
            return goal == null || goal <= 0 ? null : Math.min(1.0, completed.size() / (double) goal);
        }
    }

    private final ReadingRepository repository;
    private final Clock clock;

    public YearService(ReadingRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    YearService(ReadingRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public int currentYear() {
        return LocalDate.now(clock).getYear();
    }

    public YearSummary summary(int year) {
        LocalDate first = LocalDate.of(year, 1, 1);
        LocalDate last = LocalDate.of(year, 12, 31);

        return repository.inTransaction(em -> {
            // Leituras concluídas no ano (com livro e autores)
            List<Reading> completed = em.createQuery(
                    "SELECT DISTINCT r FROM Reading r " +
                            "JOIN FETCH r.book b " +
                            "LEFT JOIN FETCH b.authors " +
                            "WHERE r.status = :done AND r.endDate BETWEEN :first AND :last " +
                            "ORDER BY r.endDate DESC, r.id DESC",
                    Reading.class)
                    .setParameter("done", ReadingStatus.COMPLETED)
                    .setParameter("first", first)
                    .setParameter("last", last)
                    .getResultList();

            // Registros do diário no ano
            List<ReadingLog> logs = em.createQuery(
                    "SELECT l FROM ReadingLog l WHERE l.date BETWEEN :first AND :last",
                    ReadingLog.class)
                    .setParameter("first", first)
                    .setParameter("last", last)
                    .getResultList();

            int[] pagesPerMonth = new int[12];
            int minutes = 0;
            TreeSet<LocalDate> days = new TreeSet<>();
            for (ReadingLog log : logs) {
                int pages = log.getPagesRead() == null ? 0 : log.getPagesRead();
                pagesPerMonth[log.getDate().getMonthValue() - 1] += pages;
                minutes += log.getMinutes() == null ? 0 : log.getMinutes();
                if (pages > 0) {
                    days.add(log.getDate());
                }
            }

            // Ao concluir, as páginas que faltavam depois do último marcador
            // (ou o livro todo, se não houve diário) contam no mês da conclusão.
            Map<Long, Integer> lastPage = new HashMap<>();
            if (!completed.isEmpty()) {
                em.createQuery("SELECT l FROM ReadingLog l WHERE l.reading.id IN :ids " +
                        "ORDER BY l.date ASC, l.id ASC", ReadingLog.class)
                        .setParameter("ids", completed.stream().map(Reading::getId).toList())
                        .getResultList()
                        .forEach(l -> lastPage.put(l.getReading().getId(), l.getPage()));
            }

            int[] booksPerMonth = new int[12];
            for (Reading r : completed) {
                int month = r.getEndDate().getMonthValue() - 1;
                booksPerMonth[month]++;
                Integer total = r.getBook().getTotalPages();
                if (total != null && total > 0) {
                    pagesPerMonth[month] += Math.max(0, total - lastPage.getOrDefault(r.getId(), 0));
                }
            }

            int pagesRead = 0;
            for (int p : pagesPerMonth) {
                pagesRead += p;
            }

            Long abandoned = em.createQuery("SELECT COUNT(r) FROM Reading r " +
                    "WHERE r.status = :ab AND r.endDate BETWEEN :first AND :last", Long.class)
                    .setParameter("ab", ReadingStatus.ABANDONED)
                    .setParameter("first", first)
                    .setParameter("last", last)
                    .getSingleResult();

            Long inProgress = em.createQuery("SELECT COUNT(r) FROM Reading r WHERE r.status IN :open",
                    Long.class)
                    .setParameter("open", List.of(ReadingStatus.READING, ReadingStatus.PAUSED))
                    .getSingleResult();

            Double avg = completed.stream()
                    .map(Reading::getRating)
                    .filter(Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .average()
                    .stream().boxed().findFirst().orElse(null);

            ReadingGoal goal = em.find(ReadingGoal.class, year);

            return new YearSummary(year, completed, pagesRead, days.size(), minutes,
                    pagesPerMonth, booksPerMonth, goal == null ? null : goal.getBookGoal(),
                    abandoned.intValue(), inProgress.intValue(), avg);
        });
    }

    /** Anos com alguma leitura (mais o ano atual), do mais recente ao mais antigo. */
    public List<Integer> availableYears() {
        return repository.inTransaction(em -> {
            TreeSet<Integer> years = new TreeSet<>();
            years.add(currentYear());
            em.createQuery("SELECT r.startDate, r.endDate FROM Reading r", Object[].class)
                    .getResultList()
                    .forEach(row -> {
                        if (row[0] != null) {
                            years.add(((LocalDate) row[0]).getYear());
                        }
                        if (row[1] != null) {
                            years.add(((LocalDate) row[1]).getYear());
                        }
                    });
            return List.copyOf(years.descendingSet());
        });
    }

    /**
     * Define a meta de livros do ano. Texto vazio remove a meta.
     *
     * @throws ValidationException se a meta for inválida
     */
    public void setGoal(int year, String goalText) {
        Integer goal = null;
        if (goalText != null && !goalText.isBlank()) {
            try {
                goal = Integer.parseInt(goalText.trim());
            } catch (NumberFormatException e) {
                goal = -1;
            }
            if (goal < 1 || goal > MAX_GOAL) {
                throw new ValidationException(Map.of("goal",
                        "A meta deve ser um número de 1 a " + MAX_GOAL + " livros."));
            }
        }
        final Integer finalGoal = goal;
        repository.inTransaction(em -> {
            ReadingGoal existing = em.find(ReadingGoal.class, year);
            if (finalGoal == null) {
                if (existing != null) {
                    em.remove(existing);
                }
            } else if (existing == null) {
                em.persist(new ReadingGoal(year, finalGoal));
            } else {
                existing.setBookGoal(finalGoal);
            }
            return null;
        });
    }
}
