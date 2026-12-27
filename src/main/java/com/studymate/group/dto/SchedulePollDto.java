package com.studymate.group.dto;

import com.studymate.group.entity.PollStatus;

import java.time.LocalDateTime;
import java.util.List;

public record SchedulePollDto(
        Long id,
        Long groupId,
        String title,
        PollStatus status,
        Long selectedOptionId,
        Long createdByUserId,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        List<SchedulePollOptionDto> options,
        int maxVotes
) {
}
