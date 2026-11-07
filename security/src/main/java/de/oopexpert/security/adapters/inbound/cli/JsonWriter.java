package de.oopexpert.security.adapters.inbound.cli;

import de.oopexpert.security.domain.model.SecuredObject;

import java.lang.reflect.RecordComponent;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public final class JsonWriter {

    private JsonWriter() {
    }

    public static String write(Object value) {
        StringBuilder json = new StringBuilder();
        append(json, value);
        return json.toString();
    }

    private static void append(StringBuilder json, Object value) {
        if (value == null) {
            json.append("null");
        } else if (value instanceof Optional<?> optional) {
            append(json, optional.orElse(null));
        } else if (value instanceof String || value instanceof Character || value instanceof Enum<?>) {
            string(json, value instanceof Enum<?> enumeration ? enumeration.name() : value.toString());
        } else if (value instanceof Number || value instanceof Boolean) {
            json.append(value);
        } else if (value instanceof SecuredObject securedObject) {
            json.append('{');
            property(json, "id", securedObject.getId(), false);
            property(json, "typeId", securedObject.getTypeId(), true);
            json.append('}');
        } else if (value instanceof Map<?, ?> map) {
            json.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) json.append(',');
                string(json, entry.getKey().toString());
                json.append(':');
                append(json, entry.getValue());
                first = false;
            }
            json.append('}');
        } else if (value instanceof Collection<?> collection) {
            json.append('[');
            boolean first = true;
            for (Object element : collection) {
                if (!first) json.append(',');
                append(json, element);
                first = false;
            }
            json.append(']');
        } else if (value.getClass().isArray()) {
            json.append('[');
            for (int index = 0; index < java.lang.reflect.Array.getLength(value); index++) {
                if (index > 0) json.append(',');
                append(json, java.lang.reflect.Array.get(value, index));
            }
            json.append(']');
        } else if (value.getClass().isRecord()) {
            json.append('{');
            RecordComponent[] components = value.getClass().getRecordComponents();
            for (int index = 0; index < components.length; index++) {
                if (index > 0) json.append(',');
                string(json, components[index].getName());
                json.append(':');
                try {
                    append(json, components[index].getAccessor().invoke(value));
                } catch (ReflectiveOperationException failure) {
                    throw new IllegalStateException("Could not serialize record", failure);
                }
            }
            json.append('}');
        } else {
            string(json, value.toString());
        }
    }

    private static void property(StringBuilder json, String name, Object value, boolean comma) {
        if (comma) json.append(',');
        string(json, name);
        json.append(':');
        append(json, value);
    }

    private static void string(StringBuilder json, String value) {
        json.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\b' -> json.append("\\b");
                case '\f' -> json.append("\\f");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        json.append('"');
    }
}
