package de.oopexpert.security.domain.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Eingebaute System-Rechte und -Rollen der Sicherheitsverwaltung.
 * Der Administrator ist aus dem Admin-Marker, der GroupMaintainer-Rolle und allen
 * uebrigen Aktionsrechten komponiert; die GroupMaintainer-Rolle enthaelt nur Gruppenrechte.
 */
public final class SecurityRights {

    private static final Set<SecurityAction> GROUP_MAINTAINER_ACTIONS = Collections.unmodifiableSet(EnumSet.of(
            SecurityAction.USER_READ,
            SecurityAction.GROUP_READ,
            SecurityAction.GROUP_CREATE,
            SecurityAction.GROUP_MEMBER_ADD,
            SecurityAction.GROUP_MEMBER_REMOVE));

    private static final Set<String> SYSTEM_RIGHT_NAMES = systemRightNames();
    private static final Set<String> SYSTEM_ROLE_NAMES = Set.of(
            SecurityDefaults.ADMIN_ROLE_NAME,
            SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);

    private SecurityRights() {
    }

    public static Set<SecurityAction> groupMaintainerActions() {
        return GROUP_MAINTAINER_ACTIONS;
    }

    /** Alle Aktionen, die direkt (nicht ueber die GroupMaintainer-Rolle) im Administrator liegen. */
    public static Set<SecurityAction> administratorDirectActions() {
        Set<SecurityAction> result = EnumSet.allOf(SecurityAction.class);
        result.removeAll(GROUP_MAINTAINER_ACTIONS);
        return Collections.unmodifiableSet(result);
    }

    public static Set<String> systemRightNames() {
        Set<String> names = new LinkedHashSet<>();
        names.add(SecurityDefaults.ADMIN_RIGHT_NAME);
        for (SecurityAction action : SecurityAction.values()) {
            names.add(action.rightName());
        }
        return Collections.unmodifiableSet(names);
    }

    public static boolean isSystemRight(String name) {
        return SYSTEM_RIGHT_NAMES.contains(name);
    }

    public static boolean isSystemRole(String name) {
        return SYSTEM_ROLE_NAMES.contains(name);
    }
}
