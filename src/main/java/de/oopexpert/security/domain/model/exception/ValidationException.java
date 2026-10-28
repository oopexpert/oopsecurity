package de.oopexpert.security.domain.model.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ValidationException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    private final LinkedHashMap<String, String> fieldErrors;

    public ValidationException(Map<String, String> fieldErrors) {
        super("Validierung fehlgeschlagen: " + fieldErrors);
        this.fieldErrors = new LinkedHashMap<>(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return Collections.unmodifiableMap(fieldErrors);
    }
}
