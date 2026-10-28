package de.oopexpert.security.bootstrap;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.UserView;

public final class SecurityDemo {

    private SecurityDemo() {
    }

    public static void run(SecurityAssembly assembly) {
        SecurityUseCase useCase = assembly.useCase();

        String initialPassword = assembly.initialAdminPassword().orElseThrow();
        LoginSession login = useCase.login(new LoginCommand(
                SecurityDefaults.ADMIN_USERNAME,
                initialPassword));
        System.out.println("Angemeldet als " + login.username());
        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(initialPassword, "Demo-Passwort-1"));

        UserView alice = useCase.createUser(new CreateUserCommand("alice", "secret123"));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));

        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        RoleView reader = useCase.createRole(new CreateRoleCommand("Reader"));
        useCase.addRightToRole(new AddRightToRoleCommand(
                reader.id(),
                read.authorityId()));

        useCase.grantPermission(new GrantPermissionCommand(
                team.subjectId(),
                reader.authorityId(),
                assembly.rootTarget()));

        boolean permitted = useCase.hasPermission(
                alice.subjectId(),
                read.authorityId(),
                assembly.rootTarget());
        System.out.println("alice darf READ: " + permitted);

        boolean admin = useCase.hasPermission(
                de.oopexpert.security.domain.model.ids.SubjectId.of(login.userId()),
                useCase.getRights().stream()
                        .filter(right -> SecurityDefaults.ADMIN_RIGHT_NAME.equals(right.name()))
                        .findFirst()
                        .orElseThrow()
                        .authorityId(),
                assembly.rootTarget());
        System.out.println("security_admin ist Administrator: " + admin);

        useCase.logout();
    }
}
