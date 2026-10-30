package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryUserRepository implements UserRepositoryPort {

    private final InMemorySecurityDatabase database;

    public InMemoryUserRepository(InMemorySecurityDatabase database) {
        this.database = Objects.requireNonNull(database);
    }

    @Override
    public Optional<AbstractUser> findById(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        return switch (subjectId.type()) {
            case USER -> Optional.<AbstractUser>ofNullable(database.users().get(subjectId.value()));
            case GROUP -> findGroupById(new GroupId(subjectId.value())).map(group -> group);
        };
    }

    @Override
    public Optional<User> findUserById(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return Optional.ofNullable(database.users().get(userId.value()));
    }

    @Override
    public Optional<Group> findGroupById(GroupId groupId) {
        Objects.requireNonNull(groupId, "groupId must not be null");
        return Optional.ofNullable(database.groups().get(groupId.value())).filter(group -> !group.isDeleted());
    }

    @Override
    public Optional<User> findUserByUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        return database.users().values().stream()
                .filter(user -> user.getName().equals(username))
                .findFirst();
    }

    @Override
    public Optional<Group> findGroupByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return database.groups().values().stream()
                .filter(group -> !group.isDeleted())
                .filter(group -> group.getName().equals(name))
                .findFirst();
    }

    @Override
    public List<User> findAllUsers() {
        return new ArrayList<>(database.users().values());
    }

    @Override
    public List<Group> findAllGroups() {
        return database.groups().values().stream()
                .filter(group -> !group.isDeleted())
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    @Override
    public void save(AbstractUser subject) {
        Objects.requireNonNull(subject, "subject must not be null");
        if (subject instanceof User user) {
            database.users().put(user.getId(), user);
            return;
        }
        if (subject instanceof Group group) {
            database.groups().put(group.getId(), group);
            return;
        }
        throw new IllegalArgumentException("Unsupported subject type: " + subject.getClass());
    }

    @Override
    public void delete(AbstractUser subject) {
        Objects.requireNonNull(subject, "subject must not be null");
        if (subject instanceof User user) {
            database.users().remove(user.getId());
            return;
        }
        if (subject instanceof Group group) {
            database.groups().remove(group.getId());
            return;
        }
        throw new IllegalArgumentException("Unsupported subject type: " + subject.getClass());
    }
}
