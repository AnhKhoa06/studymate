package com.studymate.group.dto;

import com.studymate.group.entity.TaskSourceType;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record GroupTaskDto(
        Long id,
        Long groupId,
        String title,
        Long assigneeUserId,
        String assigneeName,
        LocalDate dueDate,
        boolean completed,
        TaskSourceType sourceType,
        Long createdByUserId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
