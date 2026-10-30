package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;

public final class User extends AbstractUser {

    private String passwordHash;
    private boolean passwordChangeRequired;

    public User(long id, String username, String passwordHash) {
        super(id, username);
        setPasswordHash(passwordHash);
    }

    public boolean isPasswordChangeRequired() {
        return passwordChangeRequired;
    }

    public void requirePasswordChange() {
        this.passwordChangeRequired = true;
    }

    public void changePassword(String passwordHash) {
        setPasswordHash(passwordHash);
        this.passwordChangeRequired = false;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        this.passwordHash = passwordHash;
    }

    public void restoreState(String name, String passwordHash, boolean passwordChangeRequired) {
        rename(name);
        setPasswordHash(passwordHash);
        this.passwordChangeRequired = passwordChangeRequired;
    }

    @Override
    public SubjectId getSubjectId() {
        return SubjectId.of(new UserId(getId()));
    }

    @Override
    public String toString() {
        return "User{id=" + getId() + ", name='" + getName() + "'}";
    }
}
