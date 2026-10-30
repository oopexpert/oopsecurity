package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityApplicationServiceGroupTest {

    private static final GroupId GROUP_ID = new GroupId(1);
    private static final SubjectId ALICE_ID = SubjectId.of(new UserId(1));

    @Test
    void createGroupSavesTrimmedGroup() {
        ServiceHarness h = new ServiceHarness();
        when(h.idGenerator.nextGroupId()).thenReturn(new GroupId(3));

        GroupView created = h.service.createGroup(new CreateGroupCommand(" team "));

        assertEquals(new GroupId(3), created.id());
        assertEquals("team", created.name());
        ArgumentCaptor<Group> saved = ArgumentCaptor.forClass(Group.class);
        verify(h.userRepository).save(saved.capture());
        assertEquals(3, saved.getValue().getId());
        verify(h.securedObjectResolver).register(saved.getValue());
        verify(h.userValidation).validateGroupName(" team ");
    }

    @Test
    void createGroupRejectsExistingName() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findGroupByName("team")).thenReturn(Optional.of(group(1, "team")));

        assertThrows(DomainInvariantException.class,
                () -> h.service.createGroup(new CreateGroupCommand("team")));

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void createGroupStopsOnInvalidName() {
        ServiceHarness h = new ServiceHarness();
        doThrow(new ValidationException(Map.of("name", "ungueltig")))
                .when(h.userValidation).validateGroupName(any());

        assertThrows(ValidationException.class,
                () -> h.service.createGroup(new CreateGroupCommand("")));

        verifyNoInteractions(h.userRepository);
    }

    @Test
    void createGroupRejectsNullCommand() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NullPointerException.class, () -> h.service.createGroup(null));
    }

    @Test
    void addMemberAddsMemberAndSavesGroup() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));

        h.service.addMember(new AddMemberCommand(GROUP_ID, ALICE_ID));

        assertTrue(team.getMembers().contains(alice));
        verify(h.userRepository, org.mockito.Mockito.times(1)).save(team);
    }

    @Test
    void addMemberRejectsCycleReportedByResolver() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.subjectHierarchyResolver.wouldCreateCycle(team, alice)).thenReturn(true);

        assertThrows(DomainInvariantException.class,
                () -> h.service.addMember(new AddMemberCommand(GROUP_ID, ALICE_ID)));

        assertTrue(team.getMembers().isEmpty());
        verify(h.userRepository, never()).save(any());
    }

    @Test
    void addMemberFailsForUnknownGroup() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(user(1, "alice")));

        assertThrows(NotFoundException.class,
                () -> h.service.addMember(new AddMemberCommand(GROUP_ID, ALICE_ID)));
    }

    @Test
    void addMemberFailsForUnknownMember() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));

        assertThrows(NotFoundException.class,
                () -> h.service.addMember(new AddMemberCommand(GROUP_ID, ALICE_ID)));

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void removeMemberRemovesMemberAndSavesGroup() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        team.addMember(alice);
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));

        h.service.removeMember(new RemoveMemberCommand(GROUP_ID, ALICE_ID));

        assertFalse(team.getMembers().contains(alice));
        verify(h.userRepository).save(team);
    }

    @Test
    void removeMemberFailsForUnknownGroup() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class,
                () -> h.service.removeMember(new RemoveMemberCommand(GROUP_ID, ALICE_ID)));
    }

    @Test
    void renameGroupTrimsNameAndSavesGroup() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));

        GroupView renamed = h.service.renameGroup(new RenameGroupCommand(GROUP_ID, " new-team "));

        assertEquals("new-team", renamed.name());
        verify(h.guard).require(de.oopexpert.security.domain.model.SecurityAction.GROUP_UPDATE, h.rootTarget);
        verify(h.userRepository).save(team);
    }

    @Test
    void renameGroupAllowsSameNameWithoutSaving() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findGroupByName("team")).thenReturn(Optional.of(team));

        assertEquals("team", h.service.renameGroup(new RenameGroupCommand(GROUP_ID, "team")).name());

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void renameGroupRejectsConflictingName() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findGroupByName("other")).thenReturn(Optional.of(group(2, "other")));

        assertThrows(DomainInvariantException.class,
                () -> h.service.renameGroup(new RenameGroupCommand(GROUP_ID, "other")));

        assertEquals("team", team.getName());
        verify(h.userRepository, never()).save(any());
    }

    @Test
    void renameGroupRejectsInvalidName() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        doThrow(new ValidationException(Map.of("name", "ungueltig")))
                .when(h.userValidation).validateGroupName("");

        assertThrows(ValidationException.class,
                () -> h.service.renameGroup(new RenameGroupCommand(GROUP_ID, "")));

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void renameGroupRollsBackWhenSavingFails() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        doThrow(new IllegalStateException("save failed")).when(h.userRepository).save(team);

        assertThrows(IllegalStateException.class,
                () -> h.service.renameGroup(new RenameGroupCommand(GROUP_ID, "renamed")));

        assertEquals("team", team.getName());
    }

    @Test
    void deleteGroupMarksDeletedAndChecksAdminWithTargetExcluded() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        Group parent = group(2, "parent");
        parent.addMember(team);
        User alice = user(1, "alice");
        team.addMember(alice);
        var permission = de.oopexpert.security.testsupport.TestFixtures.permission(
                1, team, de.oopexpert.security.testsupport.TestFixtures.right(1, "READ"), team.securedObjectId());
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findAllGroups()).thenReturn(List.of(team, parent));
        when(h.userRepository.findAllUsers()).thenReturn(List.of(alice));
        when(h.permissionRepository.findAll()).thenReturn(List.of(permission));

        h.service.deleteGroup(new DeleteGroupCommand(GROUP_ID));

        assertTrue(team.isDeleted());
        assertTrue(team.getMembers().contains(alice));
        assertTrue(parent.getMembers().contains(team));
        verify(h.administrationPolicy).assertAdministratorRemains(
                h.rootTarget, List.of(alice), List.of(parent), List.of(permission));
        verify(h.userRepository, org.mockito.Mockito.times(1)).save(team);
        verify(h.permissionRepository).delete(permission);
        verify(h.securedObjectResolver).unregister(team.securedObjectId());
        verify(h.administrationPolicy).assertAdministratorRemains(
                h.rootTarget, List.of(alice), List.of(parent), List.of());
    }

    @Test
    void deleteGroupDoesNotChangeStateWhenLastAdminCheckFails() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findAllGroups()).thenReturn(List.of(team));
        doThrow(new de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException())
                .when(h.administrationPolicy).assertAdministratorRemains(any(), any(), any(), any());

        assertThrows(de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException.class,
                () -> h.service.deleteGroup(new DeleteGroupCommand(GROUP_ID)));

        assertFalse(team.isDeleted());
        verify(h.userRepository, never()).save(any());
        verify(h.permissionRepository, never()).delete(any());
        verify(h.securedObjectResolver, never()).unregister(any());
    }

    @Test
    void deleteGroupPropagatesRepositoryFailure() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.permissionRepository.findAll()).thenReturn(List.of());
        doThrow(new IllegalStateException("save failed")).when(h.userRepository).save(team);

        assertThrows(IllegalStateException.class, () -> h.service.deleteGroup(new DeleteGroupCommand(GROUP_ID)));

        verify(h.permissionRepository, never()).delete(any());
        verify(h.securedObjectResolver, never()).unregister(any());
    }

    @Test
    void deleteGroupFailsForUnknownGroup() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class, () -> h.service.deleteGroup(new DeleteGroupCommand(GROUP_ID)));
    }

    @Test
    void getGroupDelegatesToRepository() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.permissionRepository.findAll()).thenReturn(List.of());

        assertEquals(Optional.of(new GroupView(GROUP_ID, "team", Set.of())), h.service.getGroup(GROUP_ID));
        assertEquals(Optional.empty(), h.service.getGroup(new GroupId(2)));
    }

    @Test
    void getGroupsDelegatesToRepository() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findAllGroups()).thenReturn(List.of(group(1, "a"), group(2, "b")));
        when(h.subjectHierarchyResolver.effectiveSubjects(eq(h.principal), any()))
                .thenReturn(Set.of(h.principal, group(1, "a"), group(2, "b")));

        assertEquals(
                List.of(new GroupView(new GroupId(1), "a", Set.of()), new GroupView(new GroupId(2), "b", Set.of())),
                h.service.getGroups());
    }
}
