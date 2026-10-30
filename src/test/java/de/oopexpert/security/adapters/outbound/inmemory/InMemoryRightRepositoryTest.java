package de.oopexpert.security.adapters.outbound.inmemory;

import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class InMemoryRightRepositoryTest {

    private static InMemoryRightRepository newRepository() {
        return new InMemoryRightRepository(new InMemorySecurityDatabase());
    }

    @Test
    void savedRightCanBeFoundById() {
        InMemoryRightRepository repository = newRepository();
        Right read = right(1, "READ");

        repository.save(read);

        assertEquals(Optional.of(read), repository.findRightById(new RightId(1)));
        assertEquals(Optional.of(read), repository.findById(AuthorityId.of(new RightId(1))));
    }

    @Test
    void savedRoleCanBeFoundById() {
        InMemoryRightRepository repository = newRepository();
        Role reader = role(1, "Reader");

        repository.save(reader);

        assertEquals(Optional.of(reader), repository.findRoleById(new RoleId(1)));
        assertEquals(Optional.of(reader), repository.findById(AuthorityId.of(new RoleId(1))));
    }

    @Test
    void rightAndRoleWithSameIdAreStoredSeparately() {
        InMemoryRightRepository repository = newRepository();
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");

        repository.save(read);
        repository.save(reader);

        assertEquals(Optional.<AbstractRight>of(read), repository.findById(AuthorityId.of(new RightId(1))));
        assertEquals(Optional.<AbstractRight>of(reader), repository.findById(AuthorityId.of(new RoleId(1))));
    }

    @Test
    void unknownIdsAreNotFound() {
        InMemoryRightRepository repository = newRepository();

        assertTrue(repository.findRightById(new RightId(1)).isEmpty());
        assertTrue(repository.findRoleById(new RoleId(1)).isEmpty());
        assertTrue(repository.findById(AuthorityId.of(new RoleId(1))).isEmpty());
    }

    @Test
    void findsByExactName() {
        InMemoryRightRepository repository = newRepository();
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");
        repository.save(read);
        repository.save(reader);

        assertEquals(Optional.of(read), repository.findRightByName("READ"));
        assertEquals(Optional.of(reader), repository.findRoleByName("Reader"));
        assertTrue(repository.findRightByName("read").isEmpty());
        assertTrue(repository.findRoleByName("READ").isEmpty());
    }

    @Test
    void softDeletedRightIsHiddenFromQueriesAndItsNameCanBeReused() {
        InMemoryRightRepository repository = newRepository();
        Right deleted = right(1, "READ");
        deleted.markDeleted();
        repository.save(deleted);

        assertTrue(repository.findRightById(new RightId(1)).isEmpty());
        assertTrue(repository.findById(AuthorityId.of(new RightId(1))).isEmpty());
        assertTrue(repository.findRightByName("READ").isEmpty());
        assertTrue(repository.findAllRights().isEmpty());

        Right replacement = right(2, "READ");
        repository.save(replacement);
        assertEquals(Optional.of(replacement), repository.findRightByName("READ"));
    }

    @Test
    void softDeletedRoleIsHiddenFromQueriesAndItsNameCanBeReused() {
        InMemoryRightRepository repository = newRepository();
        Role deleted = role(1, "Reader");
        deleted.markDeleted();
        repository.save(deleted);

        assertTrue(repository.findRoleById(new RoleId(1)).isEmpty());
        assertTrue(repository.findById(AuthorityId.of(new RoleId(1))).isEmpty());
        assertTrue(repository.findRoleByName("Reader").isEmpty());
        assertTrue(repository.findAllRoles().isEmpty());

        Role replacement = role(2, "Reader");
        repository.save(replacement);
        assertEquals(Optional.of(replacement), repository.findRoleByName("Reader"));
    }

    @Test
    void findByNameReturnsEmptyForNull() {
        InMemoryRightRepository repository = newRepository();

        assertTrue(repository.findRightByName(null).isEmpty());
        assertTrue(repository.findRoleByName(null).isEmpty());
    }

    @Test
    void deleteRemovesRightAndRole() {
        InMemoryRightRepository repository = newRepository();
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");
        repository.save(read);
        repository.save(reader);

        repository.delete(read);
        repository.delete(reader);

        assertTrue(repository.findAllRights().isEmpty());
        assertTrue(repository.findAllRoles().isEmpty());
    }

    @Test
    void findAllReturnsCopies() {
        InMemoryRightRepository repository = newRepository();
        repository.save(right(1, "READ"));
        repository.save(role(1, "Reader"));

        List<Right> rights = repository.findAllRights();
        List<Role> roles = repository.findAllRoles();
        rights.clear();
        roles.clear();

        assertEquals(1, repository.findAllRights().size());
        assertEquals(1, repository.findAllRoles().size());
    }

    @Test
    void rejectsNullArguments() {
        InMemoryRightRepository repository = newRepository();

        assertThrows(NullPointerException.class, () -> repository.save(null));
        assertThrows(NullPointerException.class, () -> repository.delete(null));
        assertThrows(NullPointerException.class, () -> repository.findById(null));
        assertThrows(NullPointerException.class, () -> repository.findRightById(null));
        assertThrows(NullPointerException.class, () -> repository.findRoleById(null));
        assertThrows(NullPointerException.class, () -> new InMemoryRightRepository(null));
    }
}
