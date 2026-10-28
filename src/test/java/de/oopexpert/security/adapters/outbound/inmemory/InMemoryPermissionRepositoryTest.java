package de.oopexpert.security.adapters.outbound.inmemory;

import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.PermissionId;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class InMemoryPermissionRepositoryTest {

    private static InMemoryPermissionRepository newRepository() {
        return new InMemoryPermissionRepository(new InMemorySecurityDatabase());
    }

    @Test
    void saveReturnsSavedPermissionAndMakesItFindable() {
        InMemoryPermissionRepository repository = newRepository();
        Permission permission = permission(1, user(1, "alice"), right(1, "READ"), target(1));

        Permission saved = repository.save(permission);

        assertSame(permission, saved);
        assertEquals(Optional.of(permission), repository.findById(new PermissionId(1)));
    }

    @Test
    void findByIdReturnsEmptyForUnknownId() {
        assertTrue(newRepository().findById(new PermissionId(1)).isEmpty());
    }

    @Test
    void findByTripleMatchesSubjectAuthorityAndTarget() {
        InMemoryPermissionRepository repository = newRepository();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Permission permission = permission(1, alice, read, target(1));
        repository.save(permission);

        assertEquals(Optional.of(permission), repository.findByTriple(alice, read, target(1)));
        assertTrue(repository.findByTriple(user(2, "bob"), read, target(1)).isEmpty());
        assertTrue(repository.findByTriple(alice, right(2, "WRITE"), target(1)).isEmpty());
        assertTrue(repository.findByTriple(alice, read, target(2)).isEmpty());
    }

    @Test
    void findBySubjectReturnsOnlyPermissionsOfSubject() {
        InMemoryPermissionRepository repository = newRepository();
        User alice = user(1, "alice");
        Permission own = permission(1, alice, right(1, "READ"), target(1));
        Permission foreign = permission(2, user(2, "bob"), right(1, "READ"), target(1));
        repository.save(own);
        repository.save(foreign);

        assertEquals(List.of(own), repository.findBySubject(alice));
    }

    @Test
    void findAllReturnsCopy() {
        InMemoryPermissionRepository repository = newRepository();
        repository.save(permission(1, user(1, "alice"), right(1, "READ"), target(1)));

        repository.findAll().clear();

        assertEquals(1, repository.findAll().size());
    }

    @Test
    void deleteRemovesPermission() {
        InMemoryPermissionRepository repository = newRepository();
        Permission permission = permission(1, user(1, "alice"), right(1, "READ"), target(1));
        repository.save(permission);

        repository.delete(permission);

        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void rejectsNullArguments() {
        InMemoryPermissionRepository repository = newRepository();
        User alice = user(1, "alice");
        Right read = right(1, "READ");

        assertThrows(NullPointerException.class, () -> repository.save(null));
        assertThrows(NullPointerException.class, () -> repository.delete(null));
        assertThrows(NullPointerException.class, () -> repository.findById(null));
        assertThrows(NullPointerException.class, () -> repository.findBySubject(null));
        assertThrows(NullPointerException.class, () -> repository.findByTriple(null, read, target(1)));
        assertThrows(NullPointerException.class, () -> repository.findByTriple(alice, null, target(1)));
        assertThrows(NullPointerException.class, () -> repository.findByTriple(alice, read, null));
        assertThrows(NullPointerException.class, () -> new InMemoryPermissionRepository(null));
    }
}
