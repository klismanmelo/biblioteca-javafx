package ifrs.computacao.biblioteca.models;

public enum BookPriority {

    LOW("Baixa"),
    MEDIUM("Média"),
    HIGH("Alta");

    private final String label;

    BookPriority(String label) {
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
