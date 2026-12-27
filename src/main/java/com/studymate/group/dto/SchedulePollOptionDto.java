package com.studymate.group.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record SchedulePollOptionDto(
        Long id,
        LocalDate meetingDate,
        LocalTime startTime,
        LocalTime endTime,
        int voteCount,
        boolean votedByMe,
        boolean selected,
        List<String> voterNames
) {
}
