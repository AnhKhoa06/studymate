package com.studymate.insight.dto;

import com.studymate.group.dto.GroupSummaryDto;

import java.time.LocalDate;
import java.util.List;

public record RoomSuggestionResultDto(
        GroupSummaryDto group,
        LocalDate date,
        List<CommonTimeWindowDto> commonWindows,
        List<RoomSuggestionDto> suggestions,
        String noticeMessage
) {
}
