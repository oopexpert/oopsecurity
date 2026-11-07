package de.oopexpert.security.webadmin;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.math.BigDecimal;

final class Json {
    private Json() { }

    static Object parse(String text) {
        Parser parser = new Parser(text);
        Object value = parser.value();
        parser.space();
        if (parser.position != text.length()) throw new IllegalArgumentException();
        return value;
    }

    static Map<String, Object> object(String text) {
        Object parsed = parse(text);
        if (!(parsed instanceof Map<?, ?> map)) throw new IllegalArgumentException();
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, value) -> result.put((String) key, value));
        return result;
    }

    static String stringify(Object value) {
        return encode(value);
    }

    private static String encode(Object value) {
        if (value == null) return "null";
        if (value instanceof String string) return quote(string);
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Enum<?> enumValue) return quote(enumValue.name());
        if (value instanceof java.util.Optional<?> optional) return encode(optional.orElse(null));
        if (value instanceof java.util.Set<?> set) return encode(new ArrayList<>(set));
        if (value instanceof java.util.Map.Entry<?, ?> entry) return encode(entry.getValue());
        if (value instanceof de.oopexpert.security.domain.model.ids.UserId id) return encode(id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.GroupId id) return encode(id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.RightId id) return encode(id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.RoleId id) return encode(id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.PermissionId id) return encode(id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.SubjectId id) return encode(Map.of("type", id.type().name(), "value", id.value()));
        if (value instanceof de.oopexpert.security.domain.model.ids.AuthorityId id) return encode(Map.of("type", id.type().name(), "value", id.value()));
        if (value instanceof de.oopexpert.security.domain.model.ids.SecuredObjectId id) return encode(Map.of("id", id.id(), "typeId", id.typeId()));
        if (value instanceof Map<?, ?> map) {
            List<String> fields = new ArrayList<>();
            map.forEach((key, item) -> fields.add(quote(String.valueOf(key)) + ":" + encode(item)));
            return "{" + String.join(",", fields) + "}";
        }
        if (value instanceof Iterable<?> values) {
            List<String> items = new ArrayList<>();
            values.forEach(item -> items.add(encode(item)));
            return "[" + String.join(",", items) + "]";
        }
        if (value.getClass().isRecord()) {
            Map<String, Object> fields = new LinkedHashMap<>();
            try {
                for (RecordComponent component : value.getClass().getRecordComponents()) {
                    var accessor = component.getAccessor();
                    accessor.setAccessible(true);
                    Object item = accessor.invoke(value);
                    if (item instanceof Set<?> set) item = new ArrayList<>(set);
                    fields.put(component.getName(), item);
                }
            } catch (ReflectiveOperationException exception) {
                throw new IllegalArgumentException(exception);
            }
            List<String> encoded = new ArrayList<>();
            fields.forEach((key, item) -> encoded.add(quote(key) + ":" + encode(item)));
            return "{" + String.join(",", encoded) + "}";
        }
        if (value.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(value);
            List<Object> items = new ArrayList<>();
            for (int index = 0; index < length; index++) items.add(java.lang.reflect.Array.get(value, index));
            return encode(items);
        }
        if (value instanceof java.util.Map.Entry<?, ?> entry) return encode(entry.getValue());
        if (value instanceof Character character) return quote(character.toString());
        if (value.getClass().getName().startsWith("de.oopexpert.security.domain.model.ids.")) throw new IllegalArgumentException("Unsupported identifier value");
        throw new IllegalArgumentException("Unsupported JSON value");
    }

    private static Object normalize(Object value) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        if (value instanceof Character character) return character.toString();
        if (value instanceof Enum<?> enumValue) return enumValue.name();
        if (value instanceof de.oopexpert.security.domain.model.ids.UserId id) return id.value();
        if (value instanceof de.oopexpert.security.domain.model.ids.GroupId id) return id.value();
        if (value instanceof de.oopexpert.security.domain.model.ids.RightId id) return id.value();
        if (value instanceof de.oopexpert.security.domain.model.ids.RoleId id) return id.value();
        if (value instanceof de.oopexpert.security.domain.model.ids.PermissionId id) return id.value();
        if (value instanceof de.oopexpert.security.domain.model.ids.SubjectId id) return Map.of("type", id.type().name(), "value", id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.AuthorityId id) return Map.of("type", id.type().name(), "value", id.value());
        if (value instanceof de.oopexpert.security.domain.model.ids.SecuredObjectId id) return Map.of("id", id.id(), "typeId", id.typeId());
        if (value instanceof java.util.Optional<?> optional) return normalize(optional.orElse(null));
        if (value instanceof Map<?, ?>) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            ((Map<?, ?>) value).forEach((key, item) -> normalized.put(String.valueOf(key), normalize(item)));
            return normalized;
        }
        if (value instanceof Iterable<?> values) {
            List<Object> normalized = new ArrayList<>();
            values.forEach(item -> normalized.add(normalize(item)));
            return normalized;
        }
        if (value.getClass().isRecord()) return value;
        throw new IllegalArgumentException("Unsupported JSON value");
    }

    private static String quote(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (char character : value.toCharArray()) {
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> { if (character < 0x20) result.append(String.format("\\u%04x", (int) character)); else result.append(character); }
            }
        }
        return result.append('"').toString();
    }

    private static final class Parser {
        private final String input;
        private int position;
        private int depth;

        private Parser(String input) { this.input = input; }
        private void space() { while (position < input.length() && Character.isWhitespace(input.charAt(position))) position++; }

        private Object value() {
            space();
            if (++depth > 32) throw new IllegalArgumentException();
            try { return valueAtCurrentPosition(); } finally { depth--; }
        }

        private Object valueAtCurrentPosition() {
            if (position >= input.length()) throw new IllegalArgumentException();
            char current = input.charAt(position);
            if (current == '{') return object();
            if (current == '[') return array();
            if (current == '"') return string();
            if (current == 't' && literal("true")) return true;
            if (current == 'f' && literal("false")) return false;
            if (current == 'n' && literal("null")) return null;
            return number();
        }

        private Map<String, Object> object() {
            position++;
            Map<String, Object> result = new LinkedHashMap<>();
            space();
            if (take('}')) return result;
            do {
                space();
                String key = string();
                if (key.length() > 256 || result.size() >= 256 || key.isEmpty() || Set.of("__proto__", "constructor", "prototype").contains(key)) throw new IllegalArgumentException();
                space();
                require(':');
                if (result.containsKey(key)) throw new IllegalArgumentException();
                result.put(key, value());
                space();
                if (take('}')) return result;
                require(',');
            } while (true);
        }

        private List<Object> array() {
            position++;
            List<Object> result = new ArrayList<>();
            if (depth > 32) throw new IllegalArgumentException();
            space();
            if (take(']')) return result;
            do { if (result.size() >= 256) throw new IllegalArgumentException(); result.add(value()); space(); if (take(']')) return result; require(','); } while (true);
        }

        private String string() {
            require('"');
            StringBuilder result = new StringBuilder();
            while (position < input.length()) {
                char character = input.charAt(position++);
                if (character == '"') return result.toString();
                if (result.length() > 8192) throw new IllegalArgumentException();
                if (character == '\\') {
                    if (position >= input.length()) throw new IllegalArgumentException();
                    char escaped = input.charAt(position++);
                    switch (escaped) {
                        case '"', '\\', '/' -> result.append(escaped);
                        case 'b' -> result.append('\b');
                        case 'f' -> result.append('\f');
                        case 'n' -> result.append('\n');
                        case 'r' -> result.append('\r');
                        case 't' -> result.append('\t');
                        case 'u' -> { if (position + 4 > input.length()) throw new IllegalArgumentException(); try { result.append((char) Integer.parseInt(input.substring(position, position + 4), 16)); } catch (NumberFormatException exception) { throw new IllegalArgumentException(); } position += 4; }
                        default -> throw new IllegalArgumentException();
                    }
                } else { if (character < 0x20) throw new IllegalArgumentException(); result.append(character); }
            }
            throw new IllegalArgumentException();
        }

        private Number number() {
            int start = position;
            take('-');
            if (take('0')) { }
            else { int digits = position; while (position < input.length() && Character.isDigit(input.charAt(position))) position++; if (digits == position) throw new IllegalArgumentException(); }
            if (take('.')) { int digits = position; while (position < input.length() && Character.isDigit(input.charAt(position))) position++; if (digits == position) throw new IllegalArgumentException(); }
            if (position < input.length() && (input.charAt(position) == 'e' || input.charAt(position) == 'E')) { position++; if (position < input.length() && (input.charAt(position) == '+' || input.charAt(position) == '-')) position++; int digits = position; while (position < input.length() && Character.isDigit(input.charAt(position))) position++; if (digits == position) throw new IllegalArgumentException(); }
            try { return new BigDecimal(input.substring(start, position)); } catch (NumberFormatException exception) { throw new IllegalArgumentException(); }
        }

        private boolean literal(String value) { if (!input.startsWith(value, position)) return false; position += value.length(); return true; }
        private boolean take(char expected) { if (position < input.length() && input.charAt(position) == expected) { position++; return true; } return false; }
        private void require(char expected) { if (!take(expected)) throw new IllegalArgumentException(); }
    }
}
