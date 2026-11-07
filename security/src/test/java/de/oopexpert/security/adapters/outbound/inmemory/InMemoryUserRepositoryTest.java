package de.oopexpert.security.adapters.outbound.inmemory;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class InMemoryUserRepositoryTest {

    private static InMemoryUserRepository newRepository() {
        return new InMemoryUserRepository(new InMemorySecurityDatabase());
    }

    @Test
    void savedUserCanBeFoundById() {
        InMemoryUserRepository repository = newRepository();
        User alice = user(1, "alice");

        repository.save(alice);

        assertEquals(Optional.of(alice), repository.findUserById(new UserId(1)));
        assertEquals(Optional.of(alice), repository.findById(SubjectId.of(new UserId(1))));
    }

    @Test
    void savedGroupCanBeFoundById() {
        InMemoryUserRepository repository = newRepository();
        Group team = group(1, "team");

        repository.save(team);

        assertEquals(Optional.of(team), repository.findGroupById(new GroupId(1)));
        assertEquals(Optional.of(team), repository.findById(SubjectId.of(new GroupId(1))));
    }

    @Test
    void userAndGroupWithSameIdAreStoredSeparately() {
        InMemoryUserRepository repository = newRepository();
        User alice = user(1, "alice");
        Group team = group(1, "team");

        repository.save(alice);
        repository.save(team);

        assertEquals(Optional.<AbstractUser>of(alice), repository.findById(SubjectId.of(new UserId(1))));
        assertEquals(Optional.<AbstractUser>of(team), repository.findById(SubjectId.of(new GroupId(1))));
    }

    @Test
    void unknownIdsAreNotFound() {
        InMemoryUserRepository repository = newRepository();

        assertTrue(repository.findUserById(new UserId(1)).isEmpty());
        assertTrue(repository.findGroupById(new GroupId(1)).isEmpty());
        assertTrue(repository.findById(SubjectId.of(new UserId(1))).isEmpty());
    }

    @Test
    void findsByExactName() {
        InMemoryUserRepository repository = newRepository();
        User alice = user(1, "alice");
        Group team = group(1, "team");
        repository.save(alice);
        repository.save(team);

        assertEquals(Optional.of(alice), repository.findUserByUsername("alice"));
        assertEquals(Optional.of(team), repository.findGroupByName("team"));
        assertTrue(repository.findUserByUsername("ALICE").isEmpty());
        assertTrue(repository.findGroupByName("alice").isEmpty());
    }

    @Test
    void deletedGroupRemainsStoredButIsHiddenFromQueriesAndItsNameCanBeReused() {
        InMemoryUserRepository repository = newRepository();
        Group deleted = group(1, "team");
        deleted.markDeleted();
        Group replacement = group(2, "team");
        repository.save(deleted);

        assertTrue(repository.findGroupById(new GroupId(1)).isEmpty());
        assertTrue(repository.findById(SubjectId.of(new GroupId(1))).isEmpty());
        assertTrue(repository.findGroupByName("team").isEmpty());
        assertTrue(repository.findAllGroups().isEmpty());

        repository.save(replacement);

        assertEquals(Optional.of(replacement), repository.findGroupByName("team"));
        assertEquals(List.of(replacement), repository.findAllGroups());
    }

    @Test
    void findByNameReturnsEmptyForNull() {
        InMemoryUserRepository repository = newRepository();

        assertTrue(repository.findUserByUsername(null).isEmpty());
        assertTrue(repository.findGroupByName(null).isEmpty());
    }

    @Test
    void saveReplacesEntryWithSameId() {
        InMemoryUserRepository repository = newRepository();
        repository.save(user(1, "alice"));

        repository.save(user(1, "alicia"));

        assertEquals(1, repository.findAllUsers().size());
        assertEquals("alicia", repository.findAllUsers().get(0).getName());
    }

    @Test
    void deleteRemovesUserAndGroup() {
        InMemoryUserRepository repository = newRepository();
        User alice = user(1, "alice");
        Group team = group(1, "team");
        repository.save(alice);
        repository.save(team);

        repository.delete(alice);
        repository.delete(team);

        assertTrue(repository.findAllUsers().isEmpty());
        assertTrue(repository.findAllGroups().isEmpty());
    }

    @Test
    void findAllReturnsCopies() {
        InMemoryUserRepository repository = newRepository();
        repository.save(user(1, "alice"));

        List<User> users = repository.findAllUsers();
        users.clear();

        assertEquals(1, repository.findAllUsers().size());
    }

    @Test
    void repositoriesOnSeparateDatabasesAreIndependent() {
        InMemoryUserRepository first = newRepository();
        InMemoryUserRepository second = newRepository();

        first.save(user(1, "alice"));

        assertTrue(second.findAllUsers().isEmpty());
    }

    @Test
    void rejectsNullArguments() {
        InMemoryUserRepository repository = newRepository();

        assertThrows(NullPointerException.class, () -> repository.save(null));
        assertThrows(NullPointerException.class, () -> repository.delete(null));
        assertThrows(NullPointerException.class, () -> repository.findById(null));
        assertThrows(NullPointerException.class, () -> repository.findUserById(null));
        assertThrows(NullPointerException.class, () -> repository.findGroupById(null));
        assertThrows(NullPointerException.class, () -> new InMemoryUserRepository(null));
    }
}
