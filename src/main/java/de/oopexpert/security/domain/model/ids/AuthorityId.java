package de.oopexpert.security.domain.model.ids;

public record AuthorityId(AuthorityType type, long value) {

    public AuthorityId {
        if (type == null) {
            throw new IllegalArgumentException("type must not be null");
        }
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }

    public static AuthorityId of(RightId rightId) {
        return new AuthorityId(AuthorityType.RIGHT, rightId.value());
    }

    public static AuthorityId of(RoleId roleId) {
        return new AuthorityId(AuthorityType.ROLE, roleId.value());
    }

    public boolean isRight() {
        return type == AuthorityType.RIGHT;
    }

    public boolean isRole() {
        return type == AuthorityType.ROLE;
    }

    public RightId asRightId() {
        if (!isRight()) {
            throw new IllegalStateException("Authority " + this + " is not a right.");
        }
        return new RightId(value);
    }

    public RoleId asRoleId() {
        if (!isRole()) {
            throw new IllegalStateException("Authority " + this + " is not a role.");
        }
        return new RoleId(value);
    }
}
