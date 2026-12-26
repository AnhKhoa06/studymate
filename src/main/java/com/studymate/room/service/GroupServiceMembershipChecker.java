package com.studymate.room.service;

import com.studymate.group.service.GroupService;
import org.springframework.stereotype.Component;

@Component
public class GroupServiceMembershipChecker implements GroupMembershipChecker {

    private final GroupService groupService;

    public GroupServiceMembershipChecker(GroupService groupService) {
        this.groupService = groupService;
    }

    @Override
    public boolean isGroupMember(Long userId, Long groupId) {
        return groupService.isGroupMember(userId, groupId);
    }
}
