package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.NotAuthenticatedException;
import de.oopexpert.security.domain.model.exception.PasswordChangeRequiredException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Zentraler Zugriffsschutz der Sicherheitsverwaltung: ermittelt den angemeldeten Benutzer aus der Session,
 * prueft Aktionen ueber {@link SecurityAccessPolicy} und protokolliert jede Entscheidung.
 */
public final class AccessGuard {

    private final SessionPort session;
    private final UserRepositoryPort userRepository;
    private final PermissionRepositoryPort permissionRepository;
    private final SecurityAccessPolicy policy;
    private final AuditPort audit;
    private final ClockPort clock;

    public AccessGuard(
            SessionPort session,
            UserRepositoryPort userRepository,
            PermissionRepositoryPort permissionRepository,
            SecurityAccessPolicy policy,
            AuditPort audit,
            ClockPort clock) {
        this.session = Objects.requireNonNull(session);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.permissionRepository = Objects.requireNonNull(permissionRepository);
        this.policy = Objects.requireNonNull(policy);
        this.audit = Objects.requireNonNull(audit);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Angemeldeter Benutzer, ohne die Pflicht zum Passwortwechsel zu pruefen.
     */
    public User authenticatedUser() {
        Optional<LoginSession> current = session.get();
        if (current.isEmpty()) {
            throw new NotAuthenticatedException();
        }
        return userRepository.findUserById(current.get().userId())
                .orElseThrow(NotAuthenticatedException::new);
    }

    /**
     * Angemeldeter Benutzer; solange ein Passwortwechsel aussteht, ist keine Aktion erlaubt.
     */
    public User principal() {
        User user = authenticatedUser();
        if (user.isPasswordChangeRequired()) {
            throw new PasswordChangeRequiredException();
        }
        return user;
    }

    public void require(SecurityAction action, SecuredObjectId target) {
        require(action, target, null);
    }

    public void authenticateFor(SecurityAction action, SecuredObjectId target) {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(target, "target must not be null");
        try {
            principal();
        } catch (NotAuthenticatedException | PasswordChangeRequiredException e) {
            record(null, action, target, AuditEvent.Outcome.DENIED);
            throw e;
        }
    }

    public void requireOrAdministrator(
            SecurityAction action,
            SecuredObjectId target,
            SecuredObjectId administratorTarget) {
        require(action, target, Objects.requireNonNull(administratorTarget, "administratorTarget must not be null"));
    }

    public void requireOnTarget(SecurityAction action, SecuredObjectId rootTarget, SecuredObjectId target) {
        requireOnTarget(action, rootTarget, target, null);
    }

    /**
     * Zielbezogene Pruefung: erlaubt nur, wenn die Aktion exakt auf {@code target} besessen wird (keine Vererbung,
     * kein Wurzelrecht) und das Ziel - falls ein Praedikat angegeben ist - existiert. Das Praedikat wird erst nach
     * positiver Rechtepruefung aufgerufen. Schreibt genau ein Entscheidungsereignis mit dem geprueften Ziel
     * ({@code rootTarget}, wenn kein Ziel bekannt oder niemand angemeldet ist) und wirft bei Verweigerung stets
     * dieselbe {@link AccessDeniedException}, damit weder Existenz noch Fremdbesitz erkennbar werden.
     */
    public void requireOnTarget(
            SecurityAction action,
            SecuredObjectId rootTarget,
            SecuredObjectId target,
            Predicate<SecuredObjectId> targetExists) {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(rootTarget, "rootTarget must not be null");
        User user;
        try {
            user = principal();
        } catch (NotAuthenticatedException | PasswordChangeRequiredException e) {
            record(null, action, rootTarget, AuditEvent.Outcome.DENIED);
            throw e;
        }
        boolean permitted = target != null
                && check(user, action, target)
                && (targetExists == null || targetExists.test(target));
        record(user, action, target == null ? rootTarget : target,
                permitted ? AuditEvent.Outcome.ALLOWED : AuditEvent.Outcome.DENIED);
        if (!permitted) {
            throw new AccessDeniedException(action.name());
        }
    }

    /** Requires administrator status specifically, regardless of separately granted action rights. */
    public void requireAdministrator(SecurityAction action, SecuredObjectId rootTarget) {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(rootTarget, "rootTarget must not be null");
        User user;
        try {
            user = principal();
        } catch (NotAuthenticatedException | PasswordChangeRequiredException e) {
            record(null, action, rootTarget, AuditEvent.Outcome.DENIED);
            throw e;
        }
        boolean administrator = policy.isAdministrator(
                user,
                rootTarget,
                permissionRepository.findAll(),
                userRepository.findAllGroups());
        record(user, action, rootTarget, administrator ? AuditEvent.Outcome.ALLOWED : AuditEvent.Outcome.DENIED);
        if (!administrator) {
            throw new AccessDeniedException(action.name());
        }
    }

    private void require(SecurityAction action, SecuredObjectId target, SecuredObjectId administratorTarget) {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(target, "target must not be null");
        User user;
        try {
            user = principal();
        } catch (NotAuthenticatedException | PasswordChangeRequiredException e) {
            record(null, action, target, AuditEvent.Outcome.DENIED);
            throw e;
        }
        boolean permitted = check(user, action, target)
                || administratorTarget != null && policy.isAdministrator(
                        user,
                        administratorTarget,
                        permissionRepository.findAll(),
                        userRepository.findAllGroups());
        record(user, action, target, permitted ? AuditEvent.Outcome.ALLOWED : AuditEvent.Outcome.DENIED);
        if (!permitted) {
            throw new AccessDeniedException(action.name());
        }
    }

    /**
     * Prueft ohne Protokollierung und ohne Ausnahme bei fehlender Berechtigung (z. B. fuer gefilterte Lesezugriffe).
     * Ist niemand angemeldet oder steht ein Passwortwechsel aus, wird eine Ausnahme geworfen.
     */
    public boolean isPermitted(SecurityAction action, SecuredObjectId target) {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(target, "target must not be null");
        return check(principal(), action, target);
    }

    /** Returns the targets on which the authenticated principal holds the action, without auditing. */
    public Set<SecuredObjectId> permittedTargets(SecurityAction action) {
        Objects.requireNonNull(action, "action must not be null");
        User user = principal();
        return policy.permittedTargets(
                user, action, permissionRepository.findAll(), userRepository.findAllGroups());
    }

    public boolean isPermittedOrAdministrator(
            SecurityAction action,
            SecuredObjectId target,
            SecuredObjectId administratorTarget) {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(target, "target must not be null");
        Objects.requireNonNull(administratorTarget, "administratorTarget must not be null");
        User user = principal();
        return check(user, action, target)
                || policy.isAdministrator(
                        user,
                        administratorTarget,
                        permissionRepository.findAll(),
                        userRepository.findAllGroups());
    }

    private boolean check(User user, SecurityAction action, SecuredObjectId target) {
        return policy.isPermitted(
                user,
                action,
                target,
                permissionRepository.findAll(),
                userRepository.findAllGroups());
    }

    private void record(User user, SecurityAction action, SecuredObjectId target, AuditEvent.Outcome outcome) {
        AuditEvent event = new AuditEvent(
                clock.currentTimeMillis(),
                user == null ? null : user.getName(),
                action.name(),
                target.typeId() + "#" + target.id(),
                outcome);
        audit.publish(event);
    }
}
