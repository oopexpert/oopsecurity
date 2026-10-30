package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;

import java.util.List;
import java.util.Optional;

public interface UserRepositoryPort {

    /** Resolves a subject to the canonical instance in this repository's current object graph. */
    Optional<AbstractUser> findById(SubjectId subjectId);

    Optional<User> findUserById(UserId userId);

    Optional<Group> findGroupById(GroupId groupId);

    Optional<User> findUserByUsername(String username);

    Optional<Group> findGroupByName(String name);

    List<User> findAllUsers();

    /** Liefert nur aktive Gruppen; Mitgliederbeziehungen sind als Entity-Beziehungen zu erhalten. */
    List<Group> findAllGroups();

    /** Persists the subject while preserving canonical group-member references. */
    void save(AbstractUser subject);

    void delete(AbstractUser subject);
}
