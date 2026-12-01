package com.studymate.room.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record RoomClassScheduleDto(
        Long id,
        Long roomId,
        String roomCode,
        String building,
        int dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        String subject,
        LocalDate startDate,
        LocalDate endDate
) {
}