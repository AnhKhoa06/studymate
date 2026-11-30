package com.studymate.insight.dto;

public record RoomUtilizationDto(
        Long roomId,
        String roomCode,
        String building,
        int capacity,
        String status,
        long bookingCount,
        long abandonedCount
) {
}
