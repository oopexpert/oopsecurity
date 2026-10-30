package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.List;
import java.util.Optional;

public interface RightRepositoryPort {

    /** Resolves the canonical authority instance, including nested role references. */
    Optional<AbstractRight> findById(AuthorityId authorityId);

    Optional<Right> findRightById(RightId rightId);

    Optional<Role> findRoleById(RoleId roleId);

    Optional<Right> findRightByName(String name);

    Optional<Role> findRoleByName(String name);

    /** Liefert nur aktive Rechte; verschachtelte Rollenreferenzen muessen im Objektgraphen aufgeloest sein. */
    List<Right> findAllRights();

    /** Liefert nur aktive Rollen mit ihren gespeicherten, rekonstruierten Authority-Referenzen. */
    List<Role> findAllRoles();

    /** Persists the authority while preserving canonical references in role composition. */
    void save(AbstractRight authority);

    void delete(AbstractRight authority);
}
