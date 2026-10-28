package de.oopexpert.security.testsupport;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

public final class TestFixtures {

    public static final String TARGET_TYPE = "test.Target";

    private TestFixtures() {
    }

    public static User user(long id, String name) {
        return new User(id, name, "hash-" + id);
    }

    public static Group group(long id, String name) {
        return new Group(id, name);
    }

    public static Right right(long id, String name) {
        return new Right(id, name);
    }

    public static Role role(long id, String name) {
        return new Role(id, name);
    }

    public static SecuredObjectId target(long id) {
        return new SecuredObjectId(id, TARGET_TYPE);
    }

    public static Permission permission(
            long id,
            AbstractUser subject,
            AbstractRight authority,
            SecuredObjectId target) {
        return new Permission(new PermissionId(id), subject, authority, target);
    }
}
