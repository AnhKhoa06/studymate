package com.studymate.insight.dto;

import java.time.LocalDateTime;

public record UpcomingBookingReminderDto(
        Long bookingId,
        String roomCode,
        String building,
        Long groupId,
        String groupName,
        LocalDateTime startTime,
        LocalDateTime endTime,
        String purpose
) {
}
