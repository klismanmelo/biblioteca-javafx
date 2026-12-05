package ifrs.computacao.biblioteca.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Erro de validação com uma mensagem por campo do formulário.
 * As chaves são as constantes de {@link BookService} (FIELD_*).
 */
public class ValidationException extends IllegalArgumentException {

    private final Map<String, String> errors;

    public ValidationException(Map<String, String> errors) {
        super(String.join("\n", errors.values()));
        this.errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
