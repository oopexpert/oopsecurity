package de.oopexpert.security.domain.model.ids;

public record SubjectId(SubjectType type, long value) {

    public SubjectId {
        if (type == null) {
            throw new IllegalArgumentException("type must not be null");
        }
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }

    public static SubjectId of(UserId userId) {
        return new SubjectId(SubjectType.USER, userId.value());
    }

    public static SubjectId of(GroupId groupId) {
        return new SubjectId(SubjectType.GROUP, groupId.value());
    }

    public boolean isUser() {
        return type == SubjectType.USER;
    }

    public boolean isGroup() {
        return type == SubjectType.GROUP;
    }

    public UserId asUserId() {
        if (!isUser()) {
            throw new IllegalStateException("Subject " + this + " is not a user.");
        }
        return new UserId(value);
    }

    public GroupId asGroupId() {
        if (!isGroup()) {
            throw new IllegalStateException("Subject " + this + " is not a group.");
        }
        return new GroupId(value);
    }
}
