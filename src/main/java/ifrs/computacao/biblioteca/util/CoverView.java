package ifrs.computacao.biblioteca.util;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;

/**
 * Capa de livro com tamanho fixo. Mostra a imagem recortada para preencher
 * o quadro (sem distorcer) ou, sem imagem, uma capa tipográfica com o
 * título.
 */
public class CoverView extends StackPane {

    private static final Color[] PALETTE = {
            Color.web("#702D2D"), Color.web("#2F4A3A"), Color.web("#2D3E5C"),
            Color.web("#5C4A2D"), Color.web("#4A2D5C"), Color.web("#963F2B")
    };

    private final double width;
    private final double height;
    private final ImageView imageView = new ImageView();
    private final Label titleLabel = new Label();

    private String title = "";
    private Image image;
    private Image pending;

    public CoverView(double width, double height) {
        this.width = width;
        this.height = height;

        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        getStyleClass().add("cover-view");

        Rectangle clip = new Rectangle(width, height);
        clip.setArcWidth(14);
        clip.setArcHeight(14);
        setClip(clip);

        imageView.setFitWidth(width);
        imageView.setFitHeight(height);
        imageView.setSmooth(true);

        titleLabel.setWrapText(true);
        titleLabel.setTextAlignment(TextAlignment.LEFT);
        titleLabel.setTextFill(Color.web("#FFF9EE"));
        // Capas pequenas (painel, "Meu ano") usam margem e fonte menores
        double margin = width < 100 ? 6 : 12;
        long fontSize = width < 100 ? Math.max(8, Math.round(width / 8.5)) : Math.max(13, Math.round(width / 9));
        titleLabel.setMaxWidth(width - 2 * margin);
        titleLabel.setStyle("-fx-font-family: 'Georgia'; -fx-font-weight: bold; -fx-font-size: "
                + fontSize + "px;");
        StackPane.setAlignment(titleLabel, Pos.BOTTOM_LEFT);
        StackPane.setMargin(titleLabel, new Insets(margin));

        showTypographic();
    }

    /** Título usado na capa tipográfica (quando não há imagem). */
    public void setTitle(String title) {
        this.title = title == null ? "" : title;
        titleLabel.setText(this.title.isBlank() ? "Sem título" : this.title);
        if (image == null) {
            showTypographic();
        }
    }

    /** Carrega a capa a partir do valor salvo no banco (ou limpa, se null). */
    public void setCoverSource(String stored) {
        String url = CoverStorage.toUrl(stored);
        pending = null;
        if (url == null) {
            setImage(null);
            return;
        }
        Image loading = new Image(url, true); // carrega em segundo plano
        if (loading.getProgress() >= 1) {
            setImage(loading);
            return;
        }
        setImage(null);
        pending = loading;
        loading.progressProperty().addListener((obs, old, progress) -> {
            if (progress.doubleValue() >= 1 && pending == loading) {
                pending = null;
                setImage(loading);
            }
        });
    }

    /** Mostra a imagem informada (null volta para a capa tipográfica). */
    public void setImage(Image image) {
        if (image != this.image) {
            // Uma imagem escolhida manualmente cancela um carregamento pendente
            if (image != pending) {
                pending = null;
            }
        }
        if (image != null && image.isError()) {
            image = null;
        }
        this.image = image;

        if (image == null) {
            showTypographic();
            return;
        }

        imageView.setImage(image);
        imageView.setViewport(cropToFill(image));
        setBackground(Background.EMPTY);
        getChildren().setAll(imageView);
    }

    public boolean hasImage() {
        return image != null;
    }

    private void showTypographic() {
        Color color = PALETTE[Math.floorMod(title.hashCode(), PALETTE.length)];
        setBackground(new Background(new BackgroundFill(color, new CornerRadii(7), Insets.EMPTY)));
        titleLabel.setText(title.isBlank() ? "Sem título" : title);
        imageView.setImage(null);
        getChildren().setAll(titleLabel);
    }

    /** Recorta a imagem para ter a mesma proporção do quadro. */
    private Rectangle2D cropToFill(Image img) {
        double iw = img.getWidth();
        double ih = img.getHeight();
        if (iw <= 0 || ih <= 0) {
            return null;
        }
        double frameRatio = width / height;
        double imageRatio = iw / ih;

        if (imageRatio > frameRatio) {
            double w = ih * frameRatio;
            return new Rectangle2D((iw - w) / 2, 0, w, ih);
        }
        double h = iw / frameRatio;
        return new Rectangle2D(0, (ih - h) / 2, iw, h);
    }
}
