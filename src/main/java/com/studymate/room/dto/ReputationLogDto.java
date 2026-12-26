package com.studymate.room.dto;

import java.time.LocalDateTime;

public record ReputationLogDto(
        Long id,
        Long bookingId,
        int delta,
        int scoreAfter,
        String reason,
        LocalDateTime createdAt
) {
}
