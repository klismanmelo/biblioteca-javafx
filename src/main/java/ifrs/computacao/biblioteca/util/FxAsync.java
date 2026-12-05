package ifrs.computacao.biblioteca.util;

import javafx.concurrent.Task;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Executa acessos ao banco fora da thread da interface e devolve o resultado
 * na thread do JavaFX. Uma única thread é usada para que o SQLite receba uma
 * operação por vez.
 */
public final class FxAsync {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "db-worker");
        thread.setDaemon(true);
        return thread;
    });

    private FxAsync() {
    }

    public static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };

        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> {
            Throwable error = task.getException();
            if (!(error instanceof IllegalArgumentException)) {
                error.printStackTrace();
            }
            onError.accept(error);
        });

        EXECUTOR.submit(task);
    }
}
