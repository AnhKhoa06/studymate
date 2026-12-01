package com.studymate.room.dto;

import java.time.LocalDateTime;

public record RoomBlockDto(
        Long id,
        Long roomId,
        String roomCode,
        String building,
        LocalDateTime startTime,
        LocalDateTime endTime,
        String reason,
        LocalDateTime createdAt
) {
}