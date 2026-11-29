package com.studymate.group.service;

import com.studymate.room.service.GroupLeaderChecker;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Cai dat thuc su cua GroupLeaderChecker — interface do module room (Lich) cung cap.
 * @Primary ghi de DefaultGroupLeaderChecker (tra false) trong room.service.
 * Khi Spring khoi dong, bean nay se duoc cac service cua room dung thay cho ban mac dinh.
 */
@Primary
@Service
public class GroupLeaderCheckerImpl implements GroupLeaderChecker {

    private final GroupService groupService;

    public GroupLeaderCheckerImpl(GroupService groupService) {
        this.groupService = groupService;
    }

    @Override
    public boolean isGroupLeader(Long userId, Long groupId) {
        return groupService.isGroupLeader(userId, groupId);
    }
}
