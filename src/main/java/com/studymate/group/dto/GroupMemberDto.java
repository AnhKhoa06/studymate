package com.studymate.group.dto;

import java.time.LocalDateTime;

public record GroupMemberDto(
        Long userId,
        String fullName,
        String email,
        boolean leader,
        LocalDateTime joinedAt
) {
}
