package de.oopexpert.security.domain.service;

import de.oopexpert.security.domain.model.exception.ValidationException;

import java.util.LinkedHashMap;
import java.util.Map;

public final class UserValidation {

    private static final int MAX_USERNAME_LENGTH = 30;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_NAME_LENGTH = 100;

    public void validateUsername(String username) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (username == null || username.isBlank()) {
            errors.put("benutzername", "Benutzername darf nicht leer sein.");
        } else if (username.trim().length() > MAX_USERNAME_LENGTH) {
            errors.put("benutzername", "Benutzername darf maximal 30 Zeichen enthalten.");
        }
        throwIfErrors(errors);
    }

    public void validatePassword(String password) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (password == null || password.isBlank()) {
            errors.put("passwort", "Passwort darf nicht leer sein.");
        } else if (password.length() < MIN_PASSWORD_LENGTH) {
            errors.put("passwort", "Passwort muss mindestens " + MIN_PASSWORD_LENGTH + " Zeichen enthalten.");
        }
        throwIfErrors(errors);
    }

    public void validateGroupName(String name) {
        validateName(name, "name", MAX_USERNAME_LENGTH, "Gruppenname");
    }

    public void validateRightName(String name) {
        validateName(name, "name", MAX_NAME_LENGTH, "Rechtname");
    }

    public void validateRoleName(String name) {
        validateName(name, "name", MAX_NAME_LENGTH, "Rollenname");
    }

    private void validateName(String name, String field, int maxLength, String caption) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (name == null || name.isBlank()) {
            errors.put(field, caption + " darf nicht leer sein.");
        } else if (name.trim().length() > maxLength) {
            errors.put(field, caption + " darf maximal " + maxLength + " Zeichen enthalten.");
        }
        throwIfErrors(errors);
    }

    private void throwIfErrors(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }
}
