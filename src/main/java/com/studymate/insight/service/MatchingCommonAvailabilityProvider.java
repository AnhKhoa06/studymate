package com.studymate.insight.service;

import com.studymate.insight.dto.CommonTimeWindowDto;
import com.studymate.matching.dto.CommonAvailabilityWindowDto;
import com.studymate.matching.service.CommonAvailabilityService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Adapter nối GroupCommonAvailabilityProvider sang CommonAvailabilityService của module matching.
 */
@Component
public class MatchingCommonAvailabilityProvider implements GroupCommonAvailabilityProvider {

    private final CommonAvailabilityService commonAvailabilityService;

    public MatchingCommonAvailabilityProvider(CommonAvailabilityService commonAvailabilityService) {
        this.commonAvailabilityService = commonAvailabilityService;
    }

    @Override
    public List<CommonTimeWindowDto> findCommonWindows(List<Long> memberUserIds, LocalDate date) {
        if (memberUserIds == null || memberUserIds.isEmpty() || date == null) {
            return List.of();
        }
        List<CommonAvailabilityWindowDto> windows = commonAvailabilityService.findCommonWindows(memberUserIds, date);
        if (windows == null || windows.isEmpty()) {
            return List.of();
        }
        return windows.stream()
                .map(window -> new CommonTimeWindowDto(
                        window.startTime(),
                        window.endTime(),
                        window.matchedMemberCount(),
                        window.totalMemberCount()
                ))
                .toList();
    }
}
