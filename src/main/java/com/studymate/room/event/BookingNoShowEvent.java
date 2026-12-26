package com.studymate.room.event;

import java.time.LocalDateTime;

public record BookingNoShowEvent(
        Long bookingId,
        Long roomId,
        String roomCode,
        Long groupId,
        Long requestedByUserId,
        LocalDateTime startTime,
        LocalDateTime endTime
) {
}
