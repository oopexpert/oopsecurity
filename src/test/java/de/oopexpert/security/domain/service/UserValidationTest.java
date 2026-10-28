package de.oopexpert.security.domain.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.domain.model.exception.ValidationException;

import org.junit.jupiter.api.Test;

class UserValidationTest {

    private final UserValidation validation = new UserValidation();

    @Test
    void acceptsValidUsername() {
        assertDoesNotThrow(() -> validation.validateUsername("alice"));
    }

    @Test
    void acceptsUsernameWithExactly30Characters() {
        assertDoesNotThrow(() -> validation.validateUsername("a".repeat(30)));
    }

    @Test
    void rejectsNullBlankAndTooLongUsername() {
        assertThrows(ValidationException.class, () -> validation.validateUsername(null));
        assertThrows(ValidationException.class, () -> validation.validateUsername("   "));
        assertThrows(ValidationException.class, () -> validation.validateUsername("a".repeat(31)));
    }

    @Test
    void usernameLengthIsMeasuredAfterTrim() {
        assertDoesNotThrow(() -> validation.validateUsername("  " + "a".repeat(30) + "  "));
    }

    @Test
    void usernameErrorIsReportedForField() {
        ValidationException exception = assertThrows(ValidationException.class,
                () -> validation.validateUsername(""));

        assertEquals("Benutzername darf nicht leer sein.", exception.getFieldErrors().get("benutzername"));
    }

    @Test
    void acceptsPasswordWithMinimumLength() {
        assertDoesNotThrow(() -> validation.validatePassword("abcdefgh"));
    }

    @Test
    void rejectsNullBlankAndTooShortPassword() {
        assertThrows(ValidationException.class, () -> validation.validatePassword(null));
        assertThrows(ValidationException.class, () -> validation.validatePassword("    "));
        assertThrows(ValidationException.class, () -> validation.validatePassword("abcdefg"));
    }

    @Test
    void passwordErrorIsReportedForField() {
        ValidationException exception = assertThrows(ValidationException.class,
                () -> validation.validatePassword("abcdefg"));

        assertEquals("Passwort muss mindestens 8 Zeichen enthalten.", exception.getFieldErrors().get("passwort"));
    }

    @Test
    void groupNameIsLimitedTo30Characters() {
        assertDoesNotThrow(() -> validation.validateGroupName("g".repeat(30)));
        assertThrows(ValidationException.class, () -> validation.validateGroupName("g".repeat(31)));
        assertThrows(ValidationException.class, () -> validation.validateGroupName(" "));
        assertThrows(ValidationException.class, () -> validation.validateGroupName(null));
    }

    @Test
    void rightNameIsLimitedTo100Characters() {
        assertDoesNotThrow(() -> validation.validateRightName("r".repeat(100)));
        assertThrows(ValidationException.class, () -> validation.validateRightName("r".repeat(101)));
        assertThrows(ValidationException.class, () -> validation.validateRightName(""));
        assertThrows(ValidationException.class, () -> validation.validateRightName(null));
    }

    @Test
    void roleNameIsLimitedTo100Characters() {
        assertDoesNotThrow(() -> validation.validateRoleName("r".repeat(100)));
        assertThrows(ValidationException.class, () -> validation.validateRoleName("r".repeat(101)));
        assertThrows(ValidationException.class, () -> validation.validateRoleName(""));
        assertThrows(ValidationException.class, () -> validation.validateRoleName(null));
    }

    @Test
    void nameErrorMessagesUseCaptionOfTheEntity() {
        assertEquals("Gruppenname darf nicht leer sein.", messageOf(() -> validation.validateGroupName("")));
        assertEquals("Rechtname darf nicht leer sein.", messageOf(() -> validation.validateRightName("")));
        assertEquals("Rollenname darf nicht leer sein.", messageOf(() -> validation.validateRoleName("")));
    }

    private static String messageOf(Runnable action) {
        ValidationException exception = assertThrows(ValidationException.class, action::run);
        return exception.getFieldErrors().get("name");
    }
}
