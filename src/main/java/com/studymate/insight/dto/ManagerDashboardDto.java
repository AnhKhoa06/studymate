package com.studymate.insight.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ManagerDashboardDto(
        int days,
        LocalDateTime rangeStart,
        LocalDateTime rangeEnd,
        DashboardSummaryDto summary,
        List<PeakHourStatDto> peakHours,
        List<RoomUtilizationDto> leastUsedRooms,
        List<RoomUtilizationDto> abandonedRooms
) {
    public PeakHourStatDto topPeakHour() {
        return peakHours.stream()
                .filter(stat -> stat.bookingCount() > 0)
                .max(java.util.Comparator.comparingLong(PeakHourStatDto::bookingCount)
                        .thenComparing(PeakHourStatDto::hour, java.util.Comparator.reverseOrder()))
                .orElse(null);
    }
}
