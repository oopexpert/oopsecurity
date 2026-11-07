package de.oopexpert.security.consumer;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.view.LoginSessionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.UserView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LibraryConsumerQuickstartTest {

    @Test
    void consumerCanInitializeManageAndCheckAuthorizationUsingPublicApi() {
        SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
                .withInitialAdminPassword("initial-admin-password"));
        SecurityUseCase security = assembly.useCase();

        LoginSessionView login = security.login(new LoginCommand(
                SecurityDefaults.ADMIN_USERNAME, "initial-admin-password"));
        assertEquals(SecurityDefaults.ADMIN_USERNAME, login.username());
        security.changeOwnPassword(new ChangeOwnPasswordCommand(
                "initial-admin-password", "consumer-admin-password"));

        UserView user = security.createUser(new CreateUserCommand("consumer_user", "consumer-user-password"));
        RightView right = security.createRight(new CreateRightCommand("DOCUMENT_READ"));
        security.setAllowedAuthorities(new SetAllowedAuthoritiesCommand(
                assembly.rootTarget().typeId(), java.util.Set.of(right.authorityId())));
        security.grantPermission(new GrantPermissionCommand(
                user.subjectId(), right.authorityId(), assembly.rootTarget()));

        assertTrue(security.hasPermission(user.subjectId(), right.authorityId(), assembly.rootTarget()));
        assertFalse(security.hasPermission(user.subjectId(), right.authorityId(),
                new de.oopexpert.security.domain.model.ids.SecuredObjectId(2, "consumer.Document")));
        assertTrue(security.currentLogin().orElseThrow() instanceof LoginSessionView);
    }
}
