package ifrs.computacao.biblioteca.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Formatação de datas no padrão brasileiro. */
public final class Dates {

    public static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Dates() {
    }

    public static String format(LocalDate date) {
        return date == null ? "" : date.format(BR);
    }
}
