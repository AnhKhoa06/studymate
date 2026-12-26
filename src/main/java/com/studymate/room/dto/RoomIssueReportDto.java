package com.studymate.room.dto;

import com.studymate.room.entity.IssueCategory;
import com.studymate.room.entity.IssueStatus;

import java.time.LocalDateTime;

public record RoomIssueReportDto(
        Long id,
        Long roomId,
        String roomCode,
        String roomBuilding,
        Long bookingId,
        Long reportedByUserId,
        String reporterFullName,
        IssueCategory category,
        String description,
        IssueStatus status,
        Long resolvedByUserId,
        LocalDateTime resolvedAt,
        LocalDateTime createdAt
) {
}
