package com.studymate.insight.service;

import com.studymate.insight.dto.DashboardSummaryDto;
import com.studymate.insight.dto.ManagerDashboardDto;
import com.studymate.insight.dto.PeakHourStatDto;
import com.studymate.insight.dto.RoomUtilizationDto;
import com.studymate.insight.repository.DashboardQueryRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class DashboardService {

    private static final int DEFAULT_DAYS = 7;
    private static final int ROOM_LIST_LIMIT = 10;
    private static final int DISPLAY_START_HOUR = 7;
    private static final int DISPLAY_END_HOUR = 21;

    private final DashboardQueryRepository dashboardQueryRepository;

    public DashboardService(DashboardQueryRepository dashboardQueryRepository) {
        this.dashboardQueryRepository = dashboardQueryRepository;
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public ManagerDashboardDto getManagerDashboard(int requestedDays) {
        int days = normalizeDays(requestedDays);
        LocalDate today = LocalDate.now();
        LocalDateTime rangeStart = today.minusDays(days - 1L).atStartOfDay();
        LocalDateTime rangeEnd = today.plusDays(1L).atStartOfDay();

        DashboardSummaryDto summary = dashboardQueryRepository.fetchSummary(days, rangeStart, rangeEnd);
        List<PeakHourStatDto> rawPeakHours = dashboardQueryRepository.findPeakHours(rangeStart, rangeEnd);
        List<PeakHourStatDto> normalizedPeakHours = normalizeHourlyTimeline(rawPeakHours);
        List<RoomUtilizationDto> leastUsedRooms = dashboardQueryRepository.findLeastUsedRooms(
                rangeStart, rangeEnd, ROOM_LIST_LIMIT);
        List<RoomUtilizationDto> abandonedRooms = dashboardQueryRepository.findAbandonedRooms(
                rangeStart, rangeEnd, ROOM_LIST_LIMIT);

        return new ManagerDashboardDto(
                days,
                rangeStart,
                rangeEnd,
                summary,
                normalizedPeakHours,
                leastUsedRooms,
                abandonedRooms
        );
    }

    public int normalizeDays(int requestedDays) {
        return switch (requestedDays) {
            case 7, 30, 90 -> requestedDays;
            default -> DEFAULT_DAYS;
        };
    }

    // Lấp đầy đủ khung giờ từ 07:00 đến 21:00 để biểu đồ cột hiển thị liên tục
    private List<PeakHourStatDto> normalizeHourlyTimeline(List<PeakHourStatDto> rawStats) {
        Map<Integer, Long> countsByHour = new TreeMap<>();
        for (int hour = DISPLAY_START_HOUR; hour <= DISPLAY_END_HOUR; hour++) {
            countsByHour.put(hour, 0L);
        }
        for (PeakHourStatDto stat : rawStats) {
            countsByHour.put(stat.hour(), stat.bookingCount());
        }
        List<PeakHourStatDto> result = new ArrayList<>(countsByHour.size());
        for (Map.Entry<Integer, Long> entry : countsByHour.entrySet()) {
            result.add(new PeakHourStatDto(entry.getKey(), entry.getValue()));
        }
        return result;
    }
}
