package de.oopexpert.security.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class SecurityRightsTest {

    @Test
    void rightNameIsPrefixedActionName() {
        assertEquals("SECURITY_USER_CREATE", SecurityAction.USER_CREATE.rightName());
    }

    @Test
    void rightNamesAreUnique() {
        Set<String> names = new HashSet<>();
        for (SecurityAction action : SecurityAction.values()) {
            assertTrue(names.add(action.rightName()), action.name());
        }
    }

    @Test
    void systemRightsAreAdminMarkerPlusAllActions() {
        Set<String> names = SecurityRights.systemRightNames();

        assertEquals(SecurityAction.values().length + 1, names.size());
        assertTrue(names.contains(SecurityDefaults.ADMIN_RIGHT_NAME));
    }

    @Test
    void groupMaintainerActionsAreExcludedFromAdministratorDirectActions() {
        Set<SecurityAction> all = EnumSet.copyOf(SecurityRights.groupMaintainerActions());
        all.addAll(SecurityRights.administratorDirectActions());

        assertTrue(all.containsAll(EnumSet.allOf(SecurityAction.class)));
        assertTrue(SecurityRights.administratorDirectActions().contains(SecurityAction.ALLOWED_AUTHORITIES_SET));
        assertTrue(SecurityRights.administratorDirectActions().contains(SecurityAction.GRANTABLE_AUTHORITIES_READ));
        assertTrue(SecurityRights.administratorDirectActions().contains(SecurityAction.GRANTABLE_AUTHORITIES_SET));
        assertTrue(SecurityRights.administratorDirectActions().contains(SecurityAction.GRANTABLE_AUTHORITIES_CLEAR));
        for (SecurityAction action : SecurityRights.groupMaintainerActions()) {
            assertFalse(SecurityRights.administratorDirectActions().contains(action));
        }
    }

    @Test
    void groupMaintainerCannotManageUsersRightsOrPermissions() {
        Set<SecurityAction> actions = SecurityRights.groupMaintainerActions();

        assertFalse(actions.contains(SecurityAction.USER_CREATE));
        assertFalse(actions.contains(SecurityAction.USER_DELETE));
        assertFalse(actions.contains(SecurityAction.SECURED_OBJECT_REGISTER));
        assertFalse(actions.contains(SecurityAction.SECURED_OBJECT_UNREGISTER));
        assertFalse(actions.contains(SecurityAction.RIGHT_CREATE));
        assertFalse(actions.contains(SecurityAction.RIGHT_UPDATE));
        assertFalse(actions.contains(SecurityAction.RIGHT_DELETE));
        assertFalse(actions.contains(SecurityAction.ROLE_CREATE));
        assertFalse(actions.contains(SecurityAction.ROLE_UPDATE));
        assertFalse(actions.contains(SecurityAction.ROLE_DELETE));
        assertFalse(actions.contains(SecurityAction.PERMISSION_GRANT));
        assertFalse(actions.contains(SecurityAction.ROLE_RIGHT_ADD));
    }

    @Test
    void groupMaintainerCanManageGroups() {
        Set<SecurityAction> actions = SecurityRights.groupMaintainerActions();

        assertFalse(actions.contains(SecurityAction.USER_READ));
        assertTrue(actions.contains(SecurityAction.GROUP_READ));
        assertFalse(actions.contains(SecurityAction.GROUP_CREATE));
        assertFalse(actions.contains(SecurityAction.GROUP_UPDATE));
        assertFalse(actions.contains(SecurityAction.GROUP_DELETE));
        assertTrue(actions.contains(SecurityAction.GROUP_MEMBER_ADD));
        assertTrue(actions.contains(SecurityAction.GROUP_MEMBER_REMOVE));
    }

    @Test
    void recognizesSystemRightsAndRoles() {
        assertTrue(SecurityRights.isSystemRight("SECURITY_ADMIN"));
        assertTrue(SecurityRights.isSystemRight("SECURITY_GROUP_CREATE"));
        assertFalse(SecurityRights.isSystemRight("READ"));
        assertTrue(SecurityRights.isSystemRole(SecurityDefaults.ADMIN_ROLE_NAME));
        assertTrue(SecurityRights.isSystemRole(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME));
        assertFalse(SecurityRights.isSystemRole("Reader"));
    }
}
