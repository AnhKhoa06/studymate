package com.studymate.insight.dto;

import java.time.LocalDateTime;

public record WeeklyScheduleItemDto(
        Long bookingId,
        Long roomId,
        String roomCode,
        String building,
        Long groupId,
        String groupName,
        String subjectCode,
        LocalDateTime startTime,
        LocalDateTime endTime,
        String purpose,
        String status
) {
    public String statusDisplayName() {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING" -> "Chờ duyệt";
            case "APPROVED" -> "Đã duyệt";
            case "CHECKED_IN" -> "Đã check-in";
            case "COMPLETED" -> "Đã trả phòng";
            case "REJECTED" -> "Đã từ chối";
            case "CANCELLED" -> "Đã hủy";
            case "NO_SHOW" -> "Vắng mặt";
            default -> status;
        };
    }
}
