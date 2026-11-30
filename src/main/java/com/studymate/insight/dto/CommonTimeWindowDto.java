package com.studymate.insight.dto;

import java.time.Duration;
import java.time.LocalTime;

public record CommonTimeWindowDto(
        LocalTime startTime,
        LocalTime endTime,
        int matchedMemberCount,
        int totalMemberCount
) {
    public long durationMinutes() {
        return Duration.between(startTime, endTime).toMinutes();
    }
}
