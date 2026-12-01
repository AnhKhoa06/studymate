package com.studymate.insight;

import com.studymate.insight.dto.CommonTimeWindowDto;
import com.studymate.insight.service.ProfileBasedAvailabilityProvider;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.Role;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProfileBasedAvailabilityProviderTest {

    @Test
    @DisplayName("Tìm đúng khoảng giao giờ rảnh chung của các thành viên theo thứ trong tuần")
    void findCommonWindows_intersectsMemberSlotsForTargetDay() {
        ProfileService profileService = mock(ProfileService.class);
        ProfileBasedAvailabilityProvider provider = new ProfileBasedAvailabilityProvider(profileService);

        LocalDate wednesday = LocalDate.of(2026, 12, 16)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.WEDNESDAY));
        int dayVal = wednesday.getDayOfWeek().getValue();

        ProfileViewDto member1 = profileWithSlots(1L, List.of(
                new AvailabilitySlotDto(dayVal, LocalTime.of(8, 0), LocalTime.of(11, 0)),
                new AvailabilitySlotDto(dayVal, LocalTime.of(13, 30), LocalTime.of(17, 0)),
                new AvailabilitySlotDto(7, LocalTime.of(9, 0), LocalTime.of(12, 0))
        ));
        ProfileViewDto member2 = profileWithSlots(2L, List.of(
                new AvailabilitySlotDto(dayVal, LocalTime.of(14, 0), LocalTime.of(16, 30))
        ));

        when(profileService.getProfilesByUserIds(List.of(1L, 2L))).thenReturn(List.of(member1, member2));

        List<CommonTimeWindowDto> windows = provider.findCommonWindows(List.of(1L, 2L), wednesday);

        assertThat(windows).hasSize(1);
        assertThat(windows.get(0).startTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(windows.get(0).endTime()).isEqualTo(LocalTime.of(16, 30));
        assertThat(windows.get(0).matchedMemberCount()).isEqualTo(2);
        assertThat(windows.get(0).totalMemberCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Bỏ qua khoảng giao dưới 60 phút và trả rỗng khi không đủ thời lượng")
    void findCommonWindows_ignoresShortOverlapsUnder60Minutes() {
        ProfileService profileService = mock(ProfileService.class);
        ProfileBasedAvailabilityProvider provider = new ProfileBasedAvailabilityProvider(profileService);

        LocalDate monday = LocalDate.of(2026, 12, 14);
        int dayVal = monday.getDayOfWeek().getValue();

        ProfileViewDto member1 = profileWithSlots(1L, List.of(
                new AvailabilitySlotDto(dayVal, LocalTime.of(8, 0), LocalTime.of(9, 30))
        ));
        ProfileViewDto member2 = profileWithSlots(2L, List.of(
                new AvailabilitySlotDto(dayVal, LocalTime.of(9, 0), LocalTime.of(11, 0))
        ));

        when(profileService.getProfilesByUserIds(List.of(1L, 2L))).thenReturn(List.of(member1, member2));

        List<CommonTimeWindowDto> windows = provider.findCommonWindows(List.of(1L, 2L), monday);
        assertThat(windows).isEmpty();
    }

    private ProfileViewDto profileWithSlots(Long userId, List<AvailabilitySlotDto> slots) {
        return new ProfileViewDto(
                userId,
                "Sinh viên " + userId,
                "sv" + userId + "@studymate.test",
                Role.STUDENT,
                "CNTT",
                "K45",
                null,
                null,
                null,
                List.of(),
                slots,
                LocalDateTime.now()
        );
    }
}
