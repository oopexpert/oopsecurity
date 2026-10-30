package de.oopexpert.security.adapters.inbound.cli;

import java.util.ArrayList;
import java.util.List;

final class CliTokenizer {

    private CliTokenizer() {
    }

    static List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean quoted = false;
        boolean tokenStarted = false;

        for (int i = 0; i < input.length(); i++) {
            char current = input.charAt(i);
            if (current == '\\' && i + 1 < input.length()) {
                char next = input.charAt(i + 1);
                if (next == '"' || next == '\\') {
                    token.append(next);
                    tokenStarted = true;
                    i++;
                    continue;
                }
            }
            if (current == '"') {
                quoted = !quoted;
                tokenStarted = true;
            } else if (Character.isWhitespace(current) && !quoted) {
                if (tokenStarted) {
                    tokens.add(token.toString());
                    token.setLength(0);
                    tokenStarted = false;
                }
            } else {
                token.append(current);
                tokenStarted = true;
            }
        }

        if (quoted) {
            throw new IllegalArgumentException("Nicht geschlossenes Anführungszeichen.");
        }
        if (tokenStarted) {
            tokens.add(token.toString());
        }
        return List.copyOf(tokens);
    }
}
