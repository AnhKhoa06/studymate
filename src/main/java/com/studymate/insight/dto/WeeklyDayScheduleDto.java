package com.studymate.insight.dto;

import java.time.LocalDate;
import java.util.List;

public record WeeklyDayScheduleDto(
        LocalDate date,
        String dayLabel,
        boolean today,
        List<WeeklyScheduleItemDto> items
) {
}
