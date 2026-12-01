package com.studymate.insight.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record RoomSuggestionDto(
        Long roomId,
        String roomCode,
        String building,
        int capacity,
        String equipment,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        int score,
        int matchedMemberCount,
        int totalMemberCount,
        List<String> reasons
) {
}
