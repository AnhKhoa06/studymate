package com.studymate.group.dto;

import java.time.LocalDateTime;
import java.util.List;

public record GroupDetailDto(
        Long id,
        String name,
        String subjectCode,
        String subjectName,
        int maxMembers,
        int currentMemberCount,
        String description,
        Long leaderId,
        boolean viewerIsLeader,
        LocalDateTime createdAt,
        List<GroupMemberDto> members,
        List<GroupInvitationDto> pendingInvitations
) {
}
