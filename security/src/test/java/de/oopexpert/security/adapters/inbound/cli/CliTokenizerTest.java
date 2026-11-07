package de.oopexpert.security.adapters.inbound.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

class CliTokenizerTest {

    @Test
    void tokenizesEmptyAndWhitespaceInput() {
        assertEquals(List.of(), CliTokenizer.tokenize(""));
        assertEquals(List.of(), CliTokenizer.tokenize(" \t  \n"));
    }

    @Test
    void tokenizesMultipleSpacesAndQuotedNames() {
        assertEquals(
                List.of("grant", "group", "10", "role", "20", "Security Administrator"),
                CliTokenizer.tokenize("  grant   group 10 role 20 \"Security Administrator\"  "));
    }

    @Test
    void tokenizesEmptyQuotedArgumentAndEscapedQuotes() {
        assertEquals(List.of("create-role", "", "A \"special\" role"),
                CliTokenizer.tokenize("create-role \"\" \"A \\\"special\\\" role\""));
    }

    @Test
    void rejectsUnclosedQuote() {
        assertThrows(IllegalArgumentException.class, () -> CliTokenizer.tokenize("create-role \"Security Admin"));
    }
}
