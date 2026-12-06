package de.oopexpert.security.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AuditDetailsTest {

    @Test
    void rendersKeyValuePairsAndEscapesStructuralAndControlCharacters() {
        assertEquals("subject=USER#7 alice\\; admin\\=root\\\\name\\u000anext; authority=ROLE#3 Inspector",
                AuditDetails.of("subject", "USER#7 alice; admin=root\\name\nnext",
                        "authority", "ROLE#3 Inspector"));
    }

    @Test
    void rejectsIncompletePairs() {
        assertThrows(IllegalArgumentException.class, () -> AuditDetails.of("subject"));
    }
}
