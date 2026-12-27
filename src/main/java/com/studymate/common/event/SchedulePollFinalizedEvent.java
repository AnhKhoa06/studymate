package com.studymate.common.event;

import java.time.LocalDate;
import java.time.LocalTime;

public record SchedulePollFinalizedEvent(
        Long groupId,
        String groupName,
        Long pollId,
        String pollTitle,
        LocalDate meetingDate,
        LocalTime startTime,
        LocalTime endTime,
        Long finalizedByUserId
) {
}
