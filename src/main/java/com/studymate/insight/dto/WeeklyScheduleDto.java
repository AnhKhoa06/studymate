package com.studymate.insight.dto;

import java.time.LocalDate;
import java.util.List;

public record WeeklyScheduleDto(
        LocalDate weekStart,
        LocalDate weekEnd,
        LocalDate previousWeekStart,
        LocalDate nextWeekStart,
        int totalSessions,
        List<WeeklyDayScheduleDto> days
) {
}
