package de.oopexpert.security.ports.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.view.PermissionView;

import java.lang.reflect.RecordComponent;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Sichert die oeffentlichen Signaturen von Vergabe und Entzug von Berechtigungen (security 1.0.0). */
class PermissionUseCaseContractTest {

    @Test
    void grantAndRevokeKeepTheirSignatures() throws NoSuchMethodException {
        assertEquals(PermissionView.class,
                SecurityUseCase.class.getMethod("grantPermission", GrantPermissionCommand.class).getReturnType());
        assertEquals(void.class,
                SecurityUseCase.class.getMethod("revokePermission", PermissionId.class).getReturnType());
    }

    @Test
    void grantPermissionCommandKeepsItsComponents() {
        assertEquals(
                List.of("subjectId:" + SubjectId.class.getName(),
                        "authorityId:" + AuthorityId.class.getName(),
                        "target:" + SecuredObjectId.class.getName()),
                componentsOf(GrantPermissionCommand.class));
    }

    @Test
    void permissionViewKeepsItsComponents() {
        assertEquals(
                List.of("id:" + PermissionId.class.getName(),
                        "subjectId:" + SubjectId.class.getName(),
                        "authorityId:" + AuthorityId.class.getName(),
                        "target:" + SecuredObjectId.class.getName()),
                componentsOf(PermissionView.class));
    }

    private static List<String> componentsOf(Class<? extends Record> type) {
        return java.util.Arrays.stream(type.getRecordComponents())
                .map((RecordComponent component) -> component.getName() + ":" + component.getType().getName())
                .toList();
    }
}
