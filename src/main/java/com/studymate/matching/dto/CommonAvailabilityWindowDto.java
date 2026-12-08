package com.studymate.matching.dto;

import java.time.Duration;
import java.time.LocalTime;

public record CommonAvailabilityWindowDto(
        LocalTime startTime,
        LocalTime endTime,
        int matchedMemberCount,
        int totalMemberCount
) {
    public long durationMinutes() {
        return Duration.between(startTime, endTime).toMinutes();
    }
}
