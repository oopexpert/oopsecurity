package de.oopexpert.security.adapters.inbound.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.inbound.view.LoginSessionView;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityCliTest {

    private static final SecuredObjectId ROOT = new SecuredObjectId(1, "test.Root");

    @Test
    void createUserSupportsQuotedNameAndReadsPasswordFromFallbackInput() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.createUser(any())).thenReturn(new UserView(new UserId(7), "Alice Smith", false));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        SecurityCli cli = new SecurityCli(useCase, ROOT);

        cli.run(new Scanner("create-user \"Alice Smith\"\nsecret123\nquit\n"), output);

        ArgumentCaptor<CreateUserCommand> command = ArgumentCaptor.forClass(CreateUserCommand.class);
        verify(useCase).createUser(command.capture());
        assertTrue(command.getValue().username().equals("Alice Smith"));
        assertTrue(command.getValue().password().equals("secret123"));
        String text = bytes.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("user id=7 name=Alice Smith"));
        assertFalse(text.contains("secret123"));
    }

    @Test
    void loginReadsPasswordWithoutIncludingItInOutput() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.login(any())).thenReturn(new LoginSessionView(new UserId(5), "alice", 100L));
        when(useCase.getUsers()).thenReturn(List.of());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner("login alice\nsecret123\nquit\n"), output);

        ArgumentCaptor<LoginCommand> command = ArgumentCaptor.forClass(LoginCommand.class);
        verify(useCase).login(command.capture());
        assertTrue(command.getValue().password().equals("secret123"));
        assertFalse(bytes.toString(StandardCharsets.UTF_8).contains("secret123"));
    }

    @Test
    void registerObjectBuildsCliSecuredObjectFromIdAndType() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner("register-object 42 example.Document\nquit\n"), output);

        ArgumentCaptor<RegisterSecuredObjectCommand> command = ArgumentCaptor.forClass(RegisterSecuredObjectCommand.class);
        verify(useCase).registerSecuredObject(command.capture());
        SecuredObject object = command.getValue().securedObject();
        assertTrue(object.getId() == 42);
        assertTrue(object.getTypeId().equals("example.Document"));
    }

    @Test
    void malformedIdsProduceGermanErrorWithoutStacktrace() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner("delete-group nope\nquit\n"), output);

        String text = bytes.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("ID muss eine gültige Zahl sein"));
        assertFalse(text.contains("NumberFormatException"));
    }

    @Test
    void updateGroupCommandDispatchesAndPrintsResult() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.renameGroup(any())).thenReturn(
                new de.oopexpert.security.ports.inbound.view.GroupView(new GroupId(9), "New Team", java.util.Set.of()));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner("rename-group 9 \"New Team\"\nquit\n"), output);

        verify(useCase).renameGroup(new de.oopexpert.security.ports.inbound.command.RenameGroupCommand(
                new GroupId(9), "New Team"));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("group id=9 name=New Team"));
    }

    @Test
    void jsonCommandReturnsSingleParseableEnvelope() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.getGroups()).thenReturn(List.of(
                new de.oopexpert.security.ports.inbound.view.GroupView(new GroupId(4), "Team \"Blue\"", java.util.Set.of())));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        SecurityCli cli = new SecurityCli(useCase, ROOT, true);

        int exitCode = cli.runCommand(List.of("groups"), new Scanner(""), output);

        assertTrue(exitCode == 0);
        String json = bytes.toString(StandardCharsets.UTF_8).trim();
        assertTrue(json.contains("\"ok\":true"));
        assertTrue(json.contains("\"command\":\"groups\""));
        assertTrue(json.contains("\"data\":{"));
        assertTrue(json.contains("\"groups\":["));
        assertTrue(json.contains("Team \\\"Blue\\\""));
        assertTrue(json.endsWith("}"));
    }

    @Test
    void jsonCommandUsesErrorEnvelopeAndNonzeroExitCode() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        SecurityCli cli = new SecurityCli(useCase, ROOT, true);

        int exitCode = cli.runCommand(List.of("delete-group", "bad"), new Scanner(""), output);

        assertTrue(exitCode != 0);
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("\"ok\":false"));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("\"code\":\"INVALID_ARGUMENT\""));
    }

    @Test
    void jsonPasswordCommandHasNoTextPromptOrOutput() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.login(any())).thenReturn(new LoginSessionView(new UserId(5), "alice", 100L));
        when(useCase.getUsers()).thenReturn(List.of());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        SecurityCli cli = new SecurityCli(useCase, ROOT, true);

        int exitCode = cli.runCommand(List.of("login", "alice"), new Scanner("secret123\n"), output);

        String json = bytes.toString(StandardCharsets.UTF_8).trim();
        assertTrue(exitCode == 0);
        assertTrue(json.startsWith("{"));
        assertTrue(json.contains("\"ok\":true"));
        assertTrue(json.endsWith("}"));
        assertFalse(json.contains("Passwort"));
        assertFalse(json.contains("secret123"));
    }

    @Test
    void revokeUserSessionsShowsCountWithoutTokenData() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.revokeUserCliSessions(any())).thenReturn(
                new de.oopexpert.security.ports.inbound.view.RevokedUserCliSessionsView(new UserId(7), 3));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner("revoke-user-sessions 7\nquit\n"), output);

        verify(useCase).revokeUserCliSessions(new RevokeUserCliSessionsCommand(new UserId(7)));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("3 CLI-Sitzungstoken widerrufen"));
        assertFalse(bytes.toString(StandardCharsets.UTF_8).contains("bearer"));
    }

    @Test
    void jsonRevokeUserSessionsReturnsStructuredCount() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.revokeUserCliSessions(any())).thenReturn(
                new de.oopexpert.security.ports.inbound.view.RevokedUserCliSessionsView(new UserId(7), 2));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        int exitCode = new SecurityCli(useCase, ROOT, true)
                .runCommand(List.of("revoke-user-sessions", "7"), new Scanner(""), output);

        assertTrue(exitCode == 0);
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("\"revokedCount\":2"));
    }

    @Test
    void allowedAuthoritiesCommandSetsExactAuthorityPairs() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        new SecurityCli(useCase, ROOT).run(
                new Scanner("allowed-authorities example.Document set right 4 role 7\nquit\n"),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

        verify(useCase).setAllowedAuthorities(new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(
                "example.Document", java.util.Set.of(
                        de.oopexpert.security.domain.model.ids.AuthorityId.of(new de.oopexpert.security.domain.model.ids.RightId(4)),
                        de.oopexpert.security.domain.model.ids.AuthorityId.of(new de.oopexpert.security.domain.model.ids.RoleId(7)))));
    }

    @Test
    void grantableAuthoritiesCommandSetsAndClearsHolderConfiguration() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner(
                "grantable-authorities example.Document set 7 role 8 right 4\n"
                        + "grantable-authorities example.Document clear 7\nquit\n"), output);

        verify(useCase).setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                new de.oopexpert.security.domain.model.ids.RoleId(7), "example.Document", java.util.Set.of(
                        de.oopexpert.security.domain.model.ids.AuthorityId.of(
                                new de.oopexpert.security.domain.model.ids.RoleId(8)),
                        de.oopexpert.security.domain.model.ids.AuthorityId.of(
                                new de.oopexpert.security.domain.model.ids.RightId(4)))));
        verify(useCase).clearGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand(
                new de.oopexpert.security.domain.model.ids.RoleId(7), "example.Document"));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("Vergabegrenze gespeichert"));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("Vergabegrenze entfernt"));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("grantable-authorities"));
    }

    @Test
    void grantableAuthoritiesCommandListsConfigurations() {
        SecurityUseCase useCase = mock(SecurityUseCase.class);
        when(useCase.getGrantableAuthorities("example.Document")).thenReturn(List.of(
                new de.oopexpert.security.ports.inbound.view.GrantableAuthoritiesView(
                        new de.oopexpert.security.domain.model.ids.RoleId(7), "Manager", "example.Document",
                        List.of(new de.oopexpert.security.ports.inbound.view.AllowedAuthorityView(
                                de.oopexpert.security.domain.model.ids.AuthorityId.of(
                                        new de.oopexpert.security.domain.model.ids.RightId(4)), "INSPECT")))));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        new SecurityCli(useCase, ROOT).run(new Scanner("grantable-authorities example.Document list\nquit\n"), output);

        verify(useCase).getGrantableAuthorities("example.Document");
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("Rolle Manager id=7"));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("name=INSPECT"));
    }
}
