package ifrs.computacao.biblioteca.models;

public enum ReadingStatus {

    READING("Lendo"),
    PAUSED("Pausada"),
    COMPLETED("Concluída"),
    ABANDONED("Abandonada");

    private final String label;

    ReadingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Leitura ainda em andamento (lendo ou pausada). */
    public boolean isOpen() {
        return this == READING || this == PAUSED;
    }

    @Override
    public String toString() {
        return label;
    }
}
