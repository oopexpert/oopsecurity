package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SessionTokenUnavailableException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.view.LoginSessionView;
import de.oopexpert.security.ports.inbound.view.RevokedUserCliSessionsView;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.LoginAttemptTrackerPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class AuthenticationAndSessionHandler {

    private final UserRepositoryPort userRepository;
    private final PasswordHasherPort passwordHasher;
    private final SessionPort session;
    private final AccessGuard guard;
    private final AuditPort audit;
    private final ClockPort clock;
    private final LoginAttemptTrackerPort loginAttempts;
    private final UserValidation userValidation;
    private final SessionTokenPort sessionTokens;
    private final SecuredObjectId rootTarget;
    private final ServiceExecutionBoundary executionBoundary;
    private final int loginFailureThreshold;
    private final long loginFailureWindowMillis;
    private final long loginLockoutMillis;
    private volatile String dummyPasswordHash;

    AuthenticationAndSessionHandler(
            UserRepositoryPort userRepository,
            PasswordHasherPort passwordHasher,
            SessionPort session,
            AccessGuard guard,
            AuditPort audit,
            ClockPort clock,
            LoginAttemptTrackerPort loginAttempts,
            UserValidation userValidation,
            SessionTokenPort sessionTokens,
            SecuredObjectId rootTarget,
            ServiceExecutionBoundary executionBoundary,
            int loginFailureThreshold,
            Duration loginFailureWindow,
            Duration loginLockoutDuration) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.session = Objects.requireNonNull(session);
        this.guard = Objects.requireNonNull(guard);
        this.audit = Objects.requireNonNull(audit);
        this.clock = Objects.requireNonNull(clock);
        this.loginAttempts = Objects.requireNonNull(loginAttempts);
        this.userValidation = Objects.requireNonNull(userValidation);
        this.sessionTokens = sessionTokens;
        this.rootTarget = Objects.requireNonNull(rootTarget);
        this.executionBoundary = Objects.requireNonNull(executionBoundary);
        if (loginFailureThreshold <= 0) {
            throw new IllegalArgumentException("loginFailureThreshold must be positive");
        }
        this.loginFailureThreshold = loginFailureThreshold;
        this.loginFailureWindowMillis = positiveMillis(loginFailureWindow, "loginFailureWindow");
        this.loginLockoutMillis = positiveMillis(loginLockoutDuration, "loginLockoutDuration");
    }

    RevokedUserCliSessionsView revokeUserCliSessions(RevokeUserCliSessionsCommand command) {
        guard.requireAdministrator(SecurityAction.USER_CLI_SESSIONS_REVOKE, rootTarget);
        Objects.requireNonNull(command, "command must not be null");
        UserId userId = Objects.requireNonNull(command.userId(), "userId must not be null");
        User user = userRepository.findUserById(userId).orElseThrow(() -> {
            User actor = guard.principal();
            audit.publish(new AuditEvent(
                    clock.currentTimeMillis(),
                    actor.getName(),
                    SecurityAction.USER_CLI_SESSIONS_REVOKE.name(),
                    "User#" + userId.value(),
                    AuditEvent.Outcome.FAILURE));
            return new NotFoundException("User", userId);
        });
        if (sessionTokens == null) {
            throw new SessionTokenUnavailableException();
        }
        int revokedCount = sessionTokens.revokeAllForUser(userId);
        audit.publish(new AuditEvent(
                clock.currentTimeMillis(),
                guard.principal().getName(),
                SecurityAction.USER_CLI_SESSIONS_REVOKE.name(),
                "User#" + user.getId() + "; revokedCount=" + revokedCount,
                AuditEvent.Outcome.SUCCESS));
        return new RevokedUserCliSessionsView(userId, revokedCount);
    }

    LoginSessionView login(LoginCommand command) {
        Optional<User> found = executionBoundary.read(() -> userRepository.findUserByUsername(command.username()));
        long now = clock.currentTimeMillis();
        User user = found.orElse(null);
        boolean locked = user != null && loginAttempts.isLocked(new UserId(user.getId()), now);
        String storedHash = user == null || locked ? dummyHash() : user.getPasswordHash();
        boolean matches = passwordHasher.matches(command.password(), storedHash);
        if (user == null || locked || !matches) {
            if (user != null && !locked) {
                loginAttempts.recordFailure(
                        new UserId(user.getId()), now,
                        loginFailureWindowMillis, loginFailureThreshold, loginLockoutMillis);
            }
            audit(command.username(), "LOGIN", AuditEvent.Outcome.FAILURE);
            throw new LoginException();
        }

        loginAttempts.reset(new UserId(user.getId()));
        if (passwordHasher.needsRehash(storedHash)) {
            executionBoundary.write(() -> {
                user.setPasswordHash(passwordHasher.hash(command.password()));
                userRepository.save(user);
                return null;
            });
        }

        LoginSession loginSession = new LoginSession(
                new UserId(user.getId()), user.getName(), clock.currentTimeMillis());
        session.set(loginSession);
        audit(user.getName(), "LOGIN", AuditEvent.Outcome.SUCCESS);
        return toView(loginSession);
    }

    Optional<LoginSessionView> currentLogin() {
        return session.get().map(AuthenticationAndSessionHandler::toView);
    }

    void changeOwnPassword(ChangeOwnPasswordCommand command) {
        User user = guard.authenticatedUser();
        if (command.oldPassword() == null
                || !passwordHasher.matches(command.oldPassword(), user.getPasswordHash())) {
            audit(user.getName(), "CHANGE_OWN_PASSWORD", AuditEvent.Outcome.FAILURE);
            throw new ValidationException(Map.of("altesPasswort", "Das alte Passwort ist nicht korrekt."));
        }
        userValidation.validatePassword(command.newPassword());
        if (command.newPassword().equals(command.oldPassword())) {
            throw new ValidationException(Map.of("passwort", "Das neue Passwort muss sich vom alten unterscheiden."));
        }
        user.changePassword(passwordHasher.hash(command.newPassword()));
        userRepository.save(user);
        audit(user.getName(), "CHANGE_OWN_PASSWORD", AuditEvent.Outcome.SUCCESS);
    }

    void logout() {
        session.clear();
    }

    private String dummyHash() {
        String hash = dummyPasswordHash;
        if (hash == null) {
            hash = passwordHasher.hash(UUID.randomUUID().toString());
            dummyPasswordHash = hash;
        }
        return hash;
    }

    private void audit(String principal, String action, AuditEvent.Outcome outcome) {
        audit.publish(new AuditEvent(clock.currentTimeMillis(), principal, action, null, outcome));
    }

    private static LoginSessionView toView(LoginSession session) {
        return new LoginSessionView(session.userId(), session.username(), session.loginTimestamp());
    }

    private static long positiveMillis(Duration duration, String name) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive");
        }
        try {
            long millis = duration.toMillis();
            if (millis <= 0) {
                throw new IllegalArgumentException(name + " must be at least one millisecond");
            }
            return millis;
        } catch (ArithmeticException failure) {
            throw new IllegalArgumentException(name + " is too large", failure);
        }
    }
}
