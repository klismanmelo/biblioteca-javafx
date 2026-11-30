package ifrs.computacao.biblioteca;

import ifrs.computacao.biblioteca.bdConections.JpaUtil;
import ifrs.computacao.biblioteca.navigation.NavigationController;
import ifrs.computacao.biblioteca.navigation.Page;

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

        NavigationController navigationController = new NavigationController(stage);
        navigationController.navigateTo(Page.WELCOME);

        stage.show();
    }

    @Override
    public void stop() {
        JpaUtil.fechar();
    }
}