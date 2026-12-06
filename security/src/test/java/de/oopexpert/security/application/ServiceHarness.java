package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.GrantableAuthoritiesPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.LoginAttemptTrackerPort;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.Set;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Bundles freshly created Mockito mocks and the service under test.
 * Every test creates its own instance, so no state is shared between tests.
 * The {@link AccessGuard} is a mock that permits everything and reports {@link #principal} as the acting user;
 * tests that care about access control override these defaults.
 */
final class ServiceHarness {

    final UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
    final RightRepositoryPort rightRepository = mock(RightRepositoryPort.class);
    final PermissionRepositoryPort permissionRepository = mock(PermissionRepositoryPort.class);
    final AllowedAuthoritiesPort allowedAuthorities = mock(AllowedAuthoritiesPort.class);
    final GrantableAuthoritiesPort grantableAuthorities = mock(GrantableAuthoritiesPort.class);
    final SecuredObjectResolverPort securedObjectResolver = mock(SecuredObjectResolverPort.class);
    final PasswordHasherPort passwordHasher = mock(PasswordHasherPort.class);
    final IdGeneratorPort idGenerator = mock(IdGeneratorPort.class);
    final SessionPort session = mock(SessionPort.class);
    final SubjectHierarchyResolver subjectHierarchyResolver = mock(SubjectHierarchyResolver.class);
    final AuthorizationPolicy authorizationPolicy = mock(AuthorizationPolicy.class);
    final AdministrationPolicy administrationPolicy = mock(AdministrationPolicy.class);
    final UserValidation userValidation = mock(UserValidation.class);
    final AccessGuard guard = mock(AccessGuard.class);
    final SecurityAccessPolicy accessPolicy = mock(SecurityAccessPolicy.class);
    final AuditPort audit = mock(AuditPort.class);
    final ClockPort clock = mock(ClockPort.class);
    final LoginAttemptTrackerPort loginAttempts = mock(LoginAttemptTrackerPort.class);
    final SessionTokenPort sessionTokens = mock(SessionTokenPort.class);
    final UnitOfWorkPort unitOfWork = new UnitOfWorkPort() {
        @Override
        public <T> T execute(Supplier<T> work) {
            return work.get();
        }

        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public void publishAudit(de.oopexpert.security.domain.model.AuditEvent event) {
        }

        @Override
        public void publishAuditIndependently(de.oopexpert.security.domain.model.AuditEvent event) {
        }
    };
    final SecuredObjectId rootTarget = target(1000);
    final User principal = user(99, "principal");

    final SecurityApplicationService service = createService();

    private SecurityApplicationService createService() {
        when(guard.principal()).thenReturn(principal);
        when(guard.authenticatedUser()).thenReturn(principal);
        when(guard.isPermitted(any(), any())).thenReturn(true);
        when(guard.isPermittedOrAdministrator(any(), any(), any())).thenReturn(true);
        when(grantableAuthorities.findGrantableAuthorities(anyString())).thenReturn(Map.of());
        when(clock.currentTimeMillis()).thenReturn(1_000L);
        return new SecurityApplicationService(
            userRepository,
            rightRepository,
            permissionRepository,
            allowedAuthorities,
            grantableAuthorities,
            securedObjectResolver,
            passwordHasher,
            idGenerator,
            session,
            subjectHierarchyResolver,
            authorizationPolicy,
            administrationPolicy,
            userValidation,
            rootTarget,
            guard,
            accessPolicy,
            audit,
            clock,
            unitOfWork,
            loginAttempts,
            5,
            java.time.Duration.ofMinutes(15),
            java.time.Duration.ofMinutes(15),
            sessionTokens);
    }

    void allowAuthority(AuthorityId authorityId) {
        when(allowedAuthorities.findAllowedAuthorities(anyString())).thenReturn(Set.of(authorityId));
    }
}
