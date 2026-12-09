package ifrs.computacao.biblioteca.util;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.stage.Popup;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Aviso curto de sucesso que aparece no rodapé da janela e some sozinho.
 * Não bloqueia o usuário, ao contrário de um Alert.
 */
public final class Toast {

    private static final Duration VISIBLE_TIME = Duration.seconds(2.5);
    private static final Duration FADE_TIME = Duration.millis(300);

    private Toast() {
    }

    public static void success(Window owner, String message) {
        if (owner == null || !owner.isShowing()) {
            return;
        }

        Label icon = new Label("✓");
        icon.setStyle("-fx-text-fill: #9FD3A8; -fx-font-size: 15px; -fx-font-weight: bold;");
        Label text = new Label(message);
        text.setStyle("-fx-text-fill: #FFFDFA; -fx-font-size: 13px;");

        HBox box = new HBox(10, icon, text);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setStyle("-fx-background-color: #302722; -fx-background-radius: 10; -fx-padding: 12 20 12 18;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 12, 0, 0, 4);");
        box.setOpacity(0);

        Popup popup = new Popup();
        popup.getContent().add(box);
        popup.setAutoFix(true);
        popup.show(owner);

        // Centraliza no rodapé da janela depois que o tamanho é conhecido
        popup.setX(owner.getX() + (owner.getWidth() - popup.getWidth()) / 2);
        popup.setY(owner.getY() + owner.getHeight() - popup.getHeight() - 48);

        FadeTransition in = new FadeTransition(FADE_TIME, box);
        in.setToValue(1);
        FadeTransition out = new FadeTransition(FADE_TIME, box);
        out.setToValue(0);

        SequentialTransition animation = new SequentialTransition(in, new PauseTransition(VISIBLE_TIME), out);
        animation.setOnFinished(e -> popup.hide());
        animation.play();
    }
}
