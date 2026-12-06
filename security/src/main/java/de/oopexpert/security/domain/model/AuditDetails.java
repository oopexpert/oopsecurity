package de.oopexpert.security.domain.model;

import java.util.Objects;

/** Formats readable audit detail fields without allowing delimiters to change their structure. */
public final class AuditDetails {

    private AuditDetails() {
    }

    public static String of(String... keyValue) {
        Objects.requireNonNull(keyValue, "keyValue must not be null");
        if (keyValue.length % 2 != 0) {
            throw new IllegalArgumentException("Audit details must be supplied as key/value pairs");
        }
        StringBuilder details = new StringBuilder();
        for (int index = 0; index < keyValue.length; index += 2) {
            if (index > 0) {
                details.append("; ");
            }
            details.append(escape(Objects.requireNonNull(keyValue[index], "key must not be null")))
                    .append('=')
                    .append(escape(Objects.requireNonNull(keyValue[index + 1], "value must not be null")));
        }
        return details.toString();
    }

    private static String escape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '\\' -> escaped.append("\\\\");
                case ';' -> escaped.append("\\;");
                case '=' -> escaped.append("\\=");
                default -> {
                    if (Character.isISOControl(character)) {
                        escaped.append(String.format("\\u%04x", (int) character));
                    } else {
                        escaped.append(character);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
