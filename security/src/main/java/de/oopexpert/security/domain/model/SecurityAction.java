package de.oopexpert.security.domain.model;

/**
 * Aktionen der Sicherheitsverwaltung. Jede Aktion ist durch genau ein Recht geschuetzt,
 * dessen Name sich aus dem Praefix {@code SECURITY_} und dem Aktionsnamen ergibt.
 */
public enum SecurityAction {
    USER_READ,
    USER_CREATE,
    USER_UPDATE,
    USER_DELETE,
    USER_CLI_SESSIONS_REVOKE,
    SECURED_OBJECT_REGISTER,
    SECURED_OBJECT_UNREGISTER,
    GROUP_READ,
    GROUP_CREATE,
    GROUP_UPDATE,
    GROUP_DELETE,
    GROUP_MEMBER_ADD,
    GROUP_MEMBER_REMOVE,
    AUTHORITY_READ,
    RIGHT_CREATE,
    RIGHT_UPDATE,
    RIGHT_DELETE,
    ROLE_CREATE,
    ROLE_UPDATE,
    ROLE_DELETE,
    ROLE_RIGHT_ADD,
    ROLE_RIGHT_REMOVE,
    PERMISSION_READ,
    PERMISSION_GRANT,
    PERMISSION_REVOKE,
    ALLOWED_AUTHORITIES_READ,
    ALLOWED_AUTHORITIES_SET,
    GRANTABLE_AUTHORITIES_READ,
    GRANTABLE_AUTHORITIES_SET,
    GRANTABLE_AUTHORITIES_CLEAR;

    public static final String RIGHT_NAME_PREFIX = "SECURITY_";

    public String rightName() {
        return RIGHT_NAME_PREFIX + name();
    }
}
