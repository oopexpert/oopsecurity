package de.oopexpert.security.adapters.outbound.inmemory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

class InMemoryGrantableAuthoritiesTest {

    @Test
    void replacesConfigurationsAndDistinguishesEmptyFromUnconfigured() {
        InMemoryGrantableAuthorities port = new InMemoryGrantableAuthorities(new InMemorySecurityDatabase());
        RoleId manager = new RoleId(1);
        AuthorityId inspector = AuthorityId.of(new de.oopexpert.security.domain.model.ids.RoleId(2));
        AuthorityId auditor = AuthorityId.of(new de.oopexpert.security.domain.model.ids.RoleId(3));

        port.setGrantableAuthorities(manager, "Client", Set.of(inspector));
        assertEquals(Map.of(manager, Set.of(inspector)), port.findGrantableAuthorities("Client"));
        port.setGrantableAuthorities(manager, "Client", Set.of(auditor));
        assertEquals(Map.of(manager, Set.of(auditor)), port.findGrantableAuthorities("Client"));
        port.setGrantableAuthorities(manager, "Invoice", Set.of());
        assertEquals(Map.of(manager, Set.of()), port.findGrantableAuthorities("Invoice"));
        port.clearGrantableAuthorities(manager, "Invoice");
        assertEquals(Map.of(), port.findGrantableAuthorities("Invoice"));
    }

    @Test
    void rejectsNullInputsAndReturnsImmutableSnapshot() {
        InMemoryGrantableAuthorities port = new InMemoryGrantableAuthorities(new InMemorySecurityDatabase());
        RoleId manager = new RoleId(1);
        port.setGrantableAuthorities(manager, "Client", Set.of());

        assertThrows(NullPointerException.class, () -> port.findGrantableAuthorities(null));
        assertThrows(NullPointerException.class, () -> port.setGrantableAuthorities(null, "Client", Set.of()));
        assertThrows(NullPointerException.class, () -> port.setGrantableAuthorities(manager, null, Set.of()));
        assertThrows(NullPointerException.class, () -> port.setGrantableAuthorities(manager, "Client", null));
        assertThrows(UnsupportedOperationException.class,
                () -> port.findGrantableAuthorities("Client").clear());
    }
}
