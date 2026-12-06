package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecurityRights;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Legt die eingebauten System-Rechte, -Rollen und den Seed-Administrator an und gleicht
 * deren Komposition bei jedem Start ab. Der Ablauf ist idempotent.
 */
public final class SecuritySeeder {

    private final UserRepositoryPort userRepository;
    private final RightRepositoryPort rightRepository;
    private final PermissionRepositoryPort permissionRepository;
    private final PasswordHasherPort passwordHasher;
    private final IdGeneratorPort idGenerator;
    private final UnitOfWorkPort unitOfWork;
    private final AllowedAuthoritiesPort allowedAuthorities;

    public SecuritySeeder(
            UserRepositoryPort userRepository,
            RightRepositoryPort rightRepository,
            PermissionRepositoryPort permissionRepository,
            PasswordHasherPort passwordHasher,
            IdGeneratorPort idGenerator,
            UnitOfWorkPort unitOfWork,
            AllowedAuthoritiesPort allowedAuthorities) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.rightRepository = Objects.requireNonNull(rightRepository);
        this.permissionRepository = Objects.requireNonNull(permissionRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.idGenerator = Objects.requireNonNull(idGenerator);
        this.unitOfWork = Objects.requireNonNull(unitOfWork);
        this.allowedAuthorities = Objects.requireNonNull(allowedAuthorities);
    }

    /**
     * @return {@code true}, wenn der Seed-Administrator neu angelegt wurde (dann gilt das uebergebene
     *         Initialpasswort, und der Administrator muss es beim ersten Login aendern)
     */
    public boolean seed(SecuredObjectId rootTarget, String initialAdminPassword) {
        Objects.requireNonNull(rootTarget, "rootTarget must not be null");
        return unitOfWork.execute(() -> seedInTransaction(rootTarget, initialAdminPassword));
    }

    private boolean seedInTransaction(SecuredObjectId rootTarget, String initialAdminPassword) {

        for (String name : SecurityRights.systemRightNames()) {
            ensureRight(name);
        }

        Role groupMaintainer = ensureRole(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        boolean changed = false;
        for (AbstractRight right : List.copyOf(groupMaintainer.getContainedRights())) {
            if (SecurityRights.isSystemRight(right.getName())
                    && !SecurityRights.groupMaintainerActions().stream()
                            .anyMatch(action -> action.rightName().equals(right.getName()))) {
                groupMaintainer.removeRight(right);
                changed = true;
            }
        }
        for (SecurityAction action : SecurityRights.groupMaintainerActions()) {
            changed |= addIfMissing(groupMaintainer, ensureRight(action.rightName()));
        }
        saveIf(groupMaintainer, changed);

        Role admin = ensureRole(SecurityDefaults.ADMIN_ROLE_NAME);
        changed = addIfMissing(admin, ensureRight(SecurityDefaults.ADMIN_RIGHT_NAME));
        changed |= addIfMissing(admin, groupMaintainer);
        for (SecurityAction action : SecurityRights.administratorDirectActions()) {
            changed |= addIfMissing(admin, ensureRight(action.rightName()));
        }
        saveIf(admin, changed);
        Set<AuthorityId> rootAuthorities = allowedAuthorities.findAllowedAuthorities(rootTarget.typeId());
        if (!rootAuthorities.contains(admin.getAuthorityId())) {
            Set<AuthorityId> mergedRootAuthorities = new LinkedHashSet<>(rootAuthorities);
            mergedRootAuthorities.add(admin.getAuthorityId());
            allowedAuthorities.setAllowedAuthorities(rootTarget.typeId(), mergedRootAuthorities);
        }

        boolean[] created = {false};
        User adminUser = userRepository.findUserByUsername(SecurityDefaults.ADMIN_USERNAME)
                .orElseGet(() -> {
                    if (initialAdminPassword == null || initialAdminPassword.isBlank()) {
                        throw new IllegalArgumentException("initialAdminPassword must not be blank");
                    }
                    User user = new User(
                            idGenerator.nextUserId().value(),
                            SecurityDefaults.ADMIN_USERNAME,
                            passwordHasher.hash(initialAdminPassword));
                    user.requirePasswordChange();
                    userRepository.save(user);
                    created[0] = true;
                    return user;
                });

        if (permissionRepository.findByTriple(adminUser, admin, rootTarget).isEmpty()) {
            permissionRepository.save(new Permission(idGenerator.nextPermissionId(), adminUser, admin, rootTarget));
        }
        return created[0];
    }

    private Right ensureRight(String name) {
        return rightRepository.findRightByName(name).orElseGet(() -> {
            Right right = new Right(idGenerator.nextRightId().value(), name);
            rightRepository.save(right);
            return right;
        });
    }

    private Role ensureRole(String name) {
        return rightRepository.findRoleByName(name).orElseGet(() -> {
            Role role = new Role(idGenerator.nextRoleId().value(), name);
            rightRepository.save(role);
            return role;
        });
    }

    private boolean addIfMissing(Role role, AbstractRight right) {
        if (role.getContainedRights().contains(right)) {
            return false;
        }
        role.addRight(right);
        return true;
    }

    private void saveIf(Role role, boolean changed) {
        if (changed) {
            rightRepository.save(role);
        }
    }
}
