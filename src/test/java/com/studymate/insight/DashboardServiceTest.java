package com.studymate.insight;

import com.studymate.insight.dto.DashboardSummaryDto;
import com.studymate.insight.dto.ManagerDashboardDto;
import com.studymate.insight.dto.PeakHourStatDto;
import com.studymate.insight.repository.DashboardQueryRepository;
import com.studymate.insight.service.DashboardService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DashboardServiceTest {

    @Test
    @DisplayName("Chuẩn hóa tham số days ngoài {7, 30, 90} về mặc định 7 và lấp đầy trục 07:00-21:00")
    void getManagerDashboard_normalizesDaysAndHourlyTimeline() {
        DashboardQueryRepository repository = mock(DashboardQueryRepository.class);
        DashboardService service = new DashboardService(repository);

        DashboardSummaryDto summary = new DashboardSummaryDto(7, 4, 3, 5, 1, 2, 1, 1, 0, 1, 0, 14.3);
        when(repository.fetchSummary(eq(7), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(summary);
        when(repository.findPeakHours(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(
                        new PeakHourStatDto(9, 2),
                        new PeakHourStatDto(14, 4)
                ));
        when(repository.findLeastUsedRooms(any(LocalDateTime.class), any(LocalDateTime.class), anyInt()))
                .thenReturn(List.of());
        when(repository.findAbandonedRooms(any(LocalDateTime.class), any(LocalDateTime.class), anyInt()))
                .thenReturn(List.of());

        ManagerDashboardDto result = service.getManagerDashboard(999);

        assertThat(result.days()).isEqualTo(7);
        assertThat(result.peakHours()).hasSize(15); // 07:00 den 21:00
        assertThat(result.topPeakHour()).isEqualTo(new PeakHourStatDto(14, 4));
        verify(repository).fetchSummary(eq(7), any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("Chấp nhận các kỳ hợp lệ 7, 30, 90 ngày")
    void normalizeDays_acceptsAllowedWindows() {
        DashboardService service = new DashboardService(mock(DashboardQueryRepository.class));

        assertThat(service.normalizeDays(7)).isEqualTo(7);
        assertThat(service.normalizeDays(30)).isEqualTo(30);
        assertThat(service.normalizeDays(90)).isEqualTo(90);
        assertThat(service.normalizeDays(-5)).isEqualTo(7);
    }
}
