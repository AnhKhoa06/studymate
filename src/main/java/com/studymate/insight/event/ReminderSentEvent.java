package com.studymate.insight.event;

import java.time.LocalDateTime;

public record ReminderSentEvent(
        Long bookingId,
        Long groupId,
        Long recipientUserId,
        String roomCode,
        LocalDateTime startTime,
        LocalDateTime sentAt
) {
}
