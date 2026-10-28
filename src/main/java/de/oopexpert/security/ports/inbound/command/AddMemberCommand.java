package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;

public record AddMemberCommand(GroupId groupId, SubjectId memberId) {
}
