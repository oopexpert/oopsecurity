package de.oopexpert.security.domain.model.ids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.domain.model.SecuredObject;

import org.junit.jupiter.api.Test;

class SecuredObjectIdTest {

    @Test
    void rejectsNonPositiveId() {
        assertThrows(IllegalArgumentException.class, () -> new SecuredObjectId(0, "type"));
    }

    @Test
    void rejectsBlankTypeId() {
        assertThrows(IllegalArgumentException.class, () -> new SecuredObjectId(1, " "));
        assertThrows(IllegalArgumentException.class, () -> new SecuredObjectId(1, null));
    }

    @Test
    void ofSecuredObjectCopiesIdAndType() {
        SecuredObject object = new SecuredObject() {
            @Override
            public long getId() {
                return 7;
            }

            @Override
            public String getTypeId() {
                return "custom.Type";
            }
        };

        assertEquals(new SecuredObjectId(7, "custom.Type"), SecuredObjectId.of(object));
    }

    @Test
    void ofRejectsNull() {
        assertThrows(NullPointerException.class, () -> SecuredObjectId.of(null));
    }

    @Test
    void idRecordsRejectNonPositiveValues() {
        assertThrows(IllegalArgumentException.class, () -> new UserId(0));
        assertThrows(IllegalArgumentException.class, () -> new GroupId(0));
        assertThrows(IllegalArgumentException.class, () -> new RightId(0));
        assertThrows(IllegalArgumentException.class, () -> new RoleId(0));
        assertThrows(IllegalArgumentException.class, () -> new PermissionId(0));
    }
}
