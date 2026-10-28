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

    Optional<AbstractUser> findById(SubjectId subjectId);

    Optional<User> findUserById(UserId userId);

    Optional<Group> findGroupById(GroupId groupId);

    Optional<User> findUserByUsername(String username);

    Optional<Group> findGroupByName(String name);

    List<User> findAllUsers();

    List<Group> findAllGroups();

    void save(AbstractUser subject);

    void delete(AbstractUser subject);
}
