package ifrs.computacao.biblioteca.models;

public enum BookStatus {

    WISHLIST("Quero comprar"),
    TO_READ("Quero ler"),
    AVAILABLE("Disponível"),
    READING("Lendo"),
    COMPLETED("Concluído"),
    PAUSED("Pausado"),
    ABANDONED("Abandonado");

    private final String label;

    BookStatus(String label) {
        this.label = label;
    }

    /** Nome exibido na interface. */
    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
