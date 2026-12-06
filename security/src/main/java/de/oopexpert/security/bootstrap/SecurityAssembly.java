package de.oopexpert.security.bootstrap;

import de.oopexpert.security.adapters.outbound.inmemory.InMemoryIdGenerator;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryPermissionRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryAllowedAuthorities;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryGrantableAuthorities;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryRightRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecuredObjectRegistry;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecurityDatabase;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryLoginAttemptTracker;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryAuditEventStore;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryAuditEventListener;
import de.oopexpert.security.adapters.outbound.inmemory.SecuredObjectResolverRouter;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySession;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySessionTokenStore;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUserRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUnitOfWork;
import de.oopexpert.security.adapters.outbound.inmemory.Pbkdf2PasswordHasher;
import de.oopexpert.security.adapters.outbound.postgres.PostgresSecurityStore;
import de.oopexpert.security.adapters.outbound.system.SystemClock;
import de.oopexpert.security.adapters.outbound.system.SystemLoggerAudit;
import de.oopexpert.security.application.AccessGuard;
import de.oopexpert.security.application.SecurityApplicationService;
import de.oopexpert.security.application.SecuritySeeder;
import de.oopexpert.security.application.AuditEventPublisher;
import de.oopexpert.security.application.AuditEventListener;
import de.oopexpert.security.application.AuditLogListener;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.RightHierarchyResolver;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.GrantableAuthoritiesPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.LoginAttemptTrackerPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.security.SecureRandom;
import java.util.Optional;
import javax.sql.DataSource;

public final class SecurityAssembly {

    private final SecurityUseCase useCase;
    private final SecuredObjectId rootTarget;
    private final String initialAdminPassword;
    private final SessionTokenPort sessionTokens;
    private final InMemorySession session;
    private final DataSource dataSource;
    private final BusinessObjectResolverPort businessObjectResolver;

    private SecurityAssembly(
            SecurityUseCase useCase,
            SecuredObjectId rootTarget,
            String initialAdminPassword,
            SessionTokenPort sessionTokens,
            InMemorySession session,
            DataSource dataSource,
            BusinessObjectResolverPort businessObjectResolver) {
        this.useCase = useCase;
        this.rootTarget = rootTarget;
        this.sessionTokens = sessionTokens;
        this.session = session;
        this.initialAdminPassword = initialAdminPassword;
        this.dataSource = dataSource;
        this.businessObjectResolver = businessObjectResolver;
    }

    public static SecurityAssembly create() {
        return create(SecurityConfig.defaults());
    }

    public static SecurityAssembly create(SecurityConfig config) {
        return create(config, new SystemLoggerAudit());
    }

    public static SecurityAssembly create(SecurityConfig config, AuditPort audit) {
        BusinessObjectResolverPort businessObjectResolver = config.businessObjectResolver() != null
                ? config.businessObjectResolver()
                : securedObjectId -> Optional.empty();
        UserRepositoryPort userRepository;
        RightRepositoryPort rightRepository;
        PermissionRepositoryPort permissionRepository;
        AllowedAuthoritiesPort allowedAuthorities;
        GrantableAuthoritiesPort grantableAuthorities;
        SecuredObjectResolverPort securedObjectResolver;
        IdGeneratorPort idGenerator;
        UnitOfWorkPort unitOfWork;
        LoginAttemptTrackerPort loginAttempts;
        InMemoryAuditEventStore inMemoryAudit = null;
        InMemorySession session = new InMemorySession();
        PostgresSecurityStore postgresStore = null;
        SessionTokenPort sessionTokens;
        DataSource dataSource = config.dataSource();
        if (dataSource == null) {
            InMemorySecurityDatabase database = new InMemorySecurityDatabase();
            InMemoryUserRepository inMemoryUsers = new InMemoryUserRepository(database);
            InMemoryRightRepository inMemoryRights = new InMemoryRightRepository(database);
            InMemoryPermissionRepository inMemoryPermissions = new InMemoryPermissionRepository(database);
            allowedAuthorities = new InMemoryAllowedAuthorities(database);
            grantableAuthorities = new InMemoryGrantableAuthorities(database);
            InMemorySecuredObjectRegistry internalRegistry = new InMemorySecuredObjectRegistry();
            userRepository = inMemoryUsers;
            rightRepository = inMemoryRights;
            permissionRepository = inMemoryPermissions;
            securedObjectResolver = new SecuredObjectResolverRouter(internalRegistry, businessObjectResolver);
            idGenerator = new InMemoryIdGenerator(database);
            loginAttempts = new InMemoryLoginAttemptTracker();
            sessionTokens = new InMemorySessionTokenStore(session, userRepository);
            inMemoryAudit = new InMemoryAuditEventStore();
            unitOfWork = new InMemoryUnitOfWork(database, internalRegistry, inMemoryAudit);
            audit = new AuditEventPublisher(
                    java.util.List.of(
                            new InMemoryAuditEventListener(unitOfWork),
                            new AuditLogListener(audit)));
        } else {
            postgresStore = new PostgresSecurityStore(dataSource, businessObjectResolver, session);
            allowedAuthorities = postgresStore;
            grantableAuthorities = postgresStore;
            sessionTokens = postgresStore;
            userRepository = postgresStore;
            rightRepository = postgresStore;
            permissionRepository = postgresStore;
            securedObjectResolver = postgresStore;
            idGenerator = postgresStore;
            unitOfWork = postgresStore;
            loginAttempts = postgresStore;
            audit = new AuditEventPublisher(
                    java.util.List.of(
                            new de.oopexpert.security.adapters.outbound.postgres.PostgresAuditEventListener(unitOfWork),
                            new AuditLogListener(audit)));
        }
        PasswordHasherPort passwordHasher = config.passwordHasher() != null
                ? config.passwordHasher()
                : new Pbkdf2PasswordHasher();
        SystemClock clock = new SystemClock();
        SubjectHierarchyResolver subjectHierarchyResolver = new SubjectHierarchyResolver();
        RightHierarchyResolver rightHierarchyResolver = new RightHierarchyResolver();
        AuthorizationPolicy authorizationPolicy = new AuthorizationPolicy(
                subjectHierarchyResolver,
                rightHierarchyResolver);
        AdministrationPolicy administrationPolicy = new AdministrationPolicy(
                subjectHierarchyResolver,
                rightHierarchyResolver,
                SecurityDefaults.ADMIN_RIGHT_NAME);
        UserValidation userValidation = new UserValidation();

        SecurityAccessPolicy accessPolicy = new SecurityAccessPolicy(authorizationPolicy, administrationPolicy);

        SecuritySystem system = new SecuritySystem();
        if (securedObjectResolver.resolve(system.securedObjectId()).isEmpty()) {
            securedObjectResolver.register(system);
        }
        SecuredObjectId rootTarget = system.securedObjectId();

        AccessGuard guard = new AccessGuard(
                session,
                userRepository,
                permissionRepository,
                accessPolicy,
                audit,
                clock);

        SecurityApplicationService applicationService = new SecurityApplicationService(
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
                config.loginFailureThreshold(),
                config.loginFailureWindow(),
                config.loginLockoutDuration(),
                sessionTokens);

        String password = config.initialAdminPassword() != null
                ? config.initialAdminPassword()
                : generatePassword();
        SecuritySeeder seeder = new SecuritySeeder(
                userRepository,
                rightRepository,
                permissionRepository,
                passwordHasher,
                idGenerator,
                unitOfWork,
                allowedAuthorities);
        boolean adminCreated = seeder.seed(rootTarget, password);

        return new SecurityAssembly(applicationService, rootTarget, adminCreated ? password : null,
                sessionTokens, session, dataSource, businessObjectResolver);
    }

    private static String generatePassword() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        SecureRandom random = new SecureRandom();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            builder.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return builder.toString();
    }

    public SecurityUseCase useCase() {
        return useCase;
    }

    public SecuredObjectId rootTarget() {
        return rootTarget;
    }

    /**
     * Initialpasswort des Seed-Administrators, sofern er bei diesem Start neu angelegt wurde.
     * Es muss beim ersten Login geaendert werden.
     */
    public Optional<String> initialAdminPassword() {
        return Optional.ofNullable(initialAdminPassword);
    }

    public Optional<SessionTokenPort> sessionTokens() {
        return Optional.ofNullable(sessionTokens);
    }

    public void logoutSessionToken(String token) {
        if (sessionTokens == null) {
            throw new IllegalStateException("CLI session tokens require PostgreSQL storage");
        }
        sessionTokens.revoke(token);
    }

    public void logoutSessionToken() {
        if (sessionTokens == null) {
            throw new IllegalStateException("CLI session tokens require PostgreSQL storage");
        }
        sessionTokens.currentToken().ifPresent(sessionTokens::revoke);
        session.clear();
    }

    public boolean authenticateSessionToken(String token) {
        if (sessionTokens == null) {
            session.clear();
            return false;
        }
        return sessionTokens.authenticate(token);
    }

    public SecurityAssembly withAuthenticatedSession(String token) {
        if (sessionTokens == null) {
            session.clear();
            throw new IllegalStateException("Session-Token ist ungueltig oder abgelaufen");
        }
        if (!sessionTokens.authenticate(token)) {
            session.clear();
            throw new IllegalStateException("Session-Token ist ungueltig oder abgelaufen");
        }
        return this;
    }

    public void revokeSessionToken(String token) {
        if (sessionTokens == null) {
            throw new IllegalStateException("CLI session tokens require PostgreSQL storage");
        }
        sessionTokens.revoke(token);
    }
}
