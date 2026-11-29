package com.studymate.group.dto;

import com.studymate.group.entity.InvitationStatus;

import java.time.LocalDateTime;

public record GroupInvitationDto(
        Long id,
        Long groupId,
        String groupName,
        String subjectCode,
        String subjectName,
        Long invitedUserId,
        String invitedUserName,
        Long invitedById,
        String invitedByName,
        InvitationStatus status,
        LocalDateTime createdAt
) {
}
