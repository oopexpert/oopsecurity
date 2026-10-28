package de.oopexpert.security.bootstrap;

import de.oopexpert.security.adapters.outbound.inmemory.InMemoryIdGenerator;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryPermissionRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryRightRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecuredObjectRegistry;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecurityDatabase;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySession;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUserRepository;
import de.oopexpert.security.adapters.outbound.inmemory.Pbkdf2PasswordHasher;
import de.oopexpert.security.adapters.outbound.system.SystemClock;
import de.oopexpert.security.adapters.outbound.system.SystemLoggerAudit;
import de.oopexpert.security.application.AccessGuard;
import de.oopexpert.security.application.SecurityApplicationService;
import de.oopexpert.security.application.SecuritySeeder;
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
import de.oopexpert.security.ports.outbound.PasswordHasherPort;

import java.security.SecureRandom;
import java.util.Optional;

public final class SecurityAssembly {

    private final SecurityUseCase useCase;
    private final SecuredObjectId rootTarget;
    private final String initialAdminPassword;

    private SecurityAssembly(SecurityUseCase useCase, SecuredObjectId rootTarget, String initialAdminPassword) {
        this.useCase = useCase;
        this.rootTarget = rootTarget;
        this.initialAdminPassword = initialAdminPassword;
    }

    public static SecurityAssembly create() {
        return create(SecurityConfig.defaults());
    }

    public static SecurityAssembly create(SecurityConfig config) {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository userRepository = new InMemoryUserRepository(database);
        InMemoryRightRepository rightRepository = new InMemoryRightRepository(database);
        InMemoryPermissionRepository permissionRepository = new InMemoryPermissionRepository(database);
        InMemorySecuredObjectRegistry securedObjectRegistry = new InMemorySecuredObjectRegistry();
        InMemoryIdGenerator idGenerator = new InMemoryIdGenerator(database);
        InMemorySession session = new InMemorySession();
        PasswordHasherPort passwordHasher = config.passwordHasher() != null
                ? config.passwordHasher()
                : new Pbkdf2PasswordHasher();
        SystemClock clock = new SystemClock();
        SystemLoggerAudit audit = new SystemLoggerAudit();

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
        securedObjectRegistry.register(system);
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
                securedObjectRegistry,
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
                clock);

        String password = config.initialAdminPassword() != null
                ? config.initialAdminPassword()
                : generatePassword();
        SecuritySeeder seeder = new SecuritySeeder(
                userRepository,
                rightRepository,
                permissionRepository,
                passwordHasher,
                idGenerator);
        boolean adminCreated = seeder.seed(rootTarget, password);

        return new SecurityAssembly(applicationService, rootTarget, adminCreated ? password : null);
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
}
