package ifrs.computacao.biblioteca;

import ifrs.computacao.biblioteca.bdConections.JpaUtil;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;
import ifrs.computacao.biblioteca.service.SampleLibrary;
import ifrs.computacao.biblioteca.service.ServiceFactory;
import ifrs.computacao.biblioteca.util.FxAsync;

import javafx.application.Application;
import javafx.stage.Stage;

public class App extends Application {

    @Override
    public void start(Stage stage) {

        stage.setTitle("Minha Biblioteca Pessoal");

        // Esquenta o banco em paralelo, sem travar a abertura da janela
        Thread warmUp = new Thread(() -> {
            try {
                JpaUtil.warmUp();
            } catch (RuntimeException e) {
                e.printStackTrace();
            }
        }, "db-warmup");
        warmUp.setDaemon(true);
        warmUp.start();

        // Livros de exemplo com capa para a demonstração (roda uma única vez).
        // Usa a mesma fila do banco, então a biblioteca espera a importação.
        FxAsync.run(() -> new SampleLibrary(ServiceFactory.createBookService()).importIfNeeded(),
                imported -> {
                    if (imported > 0) {
                        System.out.println(imported + " livros de exemplo importados.");
                    }
                },
                error -> System.err.println("Falha ao importar os livros de exemplo: " + error));

        NavigationController navigationController = new NavigationController(stage);
        navigationController.navigateTo(Page.WELCOME);

        stage.show();
    }

    @Override
    public void stop() {
        JpaUtil.fechar();
    }
}