package com.studymate.insight;

import com.studymate.insight.dto.CommonTimeWindowDto;
import com.studymate.insight.service.MatchingCommonAvailabilityProvider;
import com.studymate.matching.dto.CommonAvailabilityWindowDto;
import com.studymate.matching.service.CommonAvailabilityService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MatchingCommonAvailabilityProviderTest {

    @Test
    @DisplayName("Ủy quyền sang CommonAvailabilityService và ánh xạ đúng DTO khung giờ chung")
    void findCommonWindows_delegatesToCommonAvailabilityService() {
        CommonAvailabilityService commonAvailabilityService = mock(CommonAvailabilityService.class);
        MatchingCommonAvailabilityProvider provider = new MatchingCommonAvailabilityProvider(commonAvailabilityService);

        LocalDate targetDate = LocalDate.of(2026, 12, 29);
        List<Long> memberIds = List.of(1L, 2L, 3L);
        when(commonAvailabilityService.findCommonWindows(memberIds, targetDate)).thenReturn(List.of(
                new CommonAvailabilityWindowDto(LocalTime.of(14, 0), LocalTime.of(16, 30), 3, 3)
        ));

        List<CommonTimeWindowDto> result = provider.findCommonWindows(memberIds, targetDate);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).startTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(result.get(0).endTime()).isEqualTo(LocalTime.of(16, 30));
        assertThat(result.get(0).matchedMemberCount()).isEqualTo(3);
        assertThat(result.get(0).totalMemberCount()).isEqualTo(3);
        verify(commonAvailabilityService).findCommonWindows(memberIds, targetDate);
    }

    @Test
    @DisplayName("Trả danh sách rỗng khi thiếu danh sách thành viên hoặc ngày")
    void findCommonWindows_emptyInput_returnsEmptyWithoutCallingService() {
        CommonAvailabilityService commonAvailabilityService = mock(CommonAvailabilityService.class);
        MatchingCommonAvailabilityProvider provider = new MatchingCommonAvailabilityProvider(commonAvailabilityService);

        assertThat(provider.findCommonWindows(List.of(), LocalDate.of(2026, 12, 29))).isEmpty();
        assertThat(provider.findCommonWindows(List.of(1L), null)).isEmpty();
        verifyNoInteractions(commonAvailabilityService);
    }
}
