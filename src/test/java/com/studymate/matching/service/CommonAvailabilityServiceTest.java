package com.studymate.matching.service;

import com.studymate.matching.dto.CommonAvailabilityWindowDto;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.Role;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommonAvailabilityServiceTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

    @Test
    void findCommonWindows_returnsEmptyWhenNoHoursOverlap() {
        ProfileService profileService = mock(ProfileService.class);
        CommonAvailabilityService service = new CommonAvailabilityService(profileService);
        when(profileService.getProfilesByUserIds(List.of(1L, 2L))).thenReturn(List.of(
                profile(1L, slot(1, "08:00", "09:00")),
                profile(2L, slot(1, "09:00", "10:00"))
        ));

        List<CommonAvailabilityWindowDto> result =
                service.findCommonWindows(List.of(1L, 2L), MONDAY);

        assertThat(result).isEmpty();
    }

    @Test
    void findCommonWindows_returnsLongestWindowsWithTheMostMembersFirst() {
        ProfileService profileService = mock(ProfileService.class);
        CommonAvailabilityService service = new CommonAvailabilityService(profileService);
        when(profileService.getProfilesByUserIds(List.of(1L, 2L, 3L))).thenReturn(List.of(
                profile(1L, slot(1, "08:00", "10:00"), slot(1, "13:00", "16:00")),
                profile(2L, slot(1, "08:00", "10:00"), slot(1, "13:00", "16:00")),
                profile(3L, slot(1, "08:30", "09:30"), slot(1, "14:00", "16:00"))
        ));

        List<CommonAvailabilityWindowDto> result =
                service.findCommonWindows(List.of(1L, 2L, 3L), MONDAY);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).startTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(result.get(0).endTime()).isEqualTo(LocalTime.of(16, 0));
        assertThat(result.get(1).startTime()).isEqualTo(LocalTime.of(8, 30));
        assertThat(result.get(1).endTime()).isEqualTo(LocalTime.of(9, 30));
        assertThat(result).allSatisfy(window -> {
            assertThat(window.matchedMemberCount()).isEqualTo(3);
            assertThat(window.totalMemberCount()).isEqualTo(3);
        });
        verify(profileService).getProfilesByUserIds(List.of(1L, 2L, 3L));
    }

    @Test
    void findCommonWindows_acceptsExactlyOneHourAndDoesNotOverlapAtTouchingBoundary() {
        ProfileService profileService = mock(ProfileService.class);
        CommonAvailabilityService service = new CommonAvailabilityService(profileService);
        when(profileService.getProfilesByUserIds(List.of(1L, 2L))).thenReturn(List.of(
                profile(1L, slot(1, "08:00", "10:00")),
                profile(2L, slot(1, "09:00", "10:00"))
        ));

        List<CommonAvailabilityWindowDto> result =
                service.findCommonWindows(List.of(1L, 2L), MONDAY);

        assertThat(result).singleElement().satisfies(window -> {
            assertThat(window.startTime()).isEqualTo(LocalTime.of(9, 0));
            assertThat(window.endTime()).isEqualTo(LocalTime.of(10, 0));
            assertThat(window.durationMinutes()).isEqualTo(60);
        });
    }

    @Test
    void findCommonWindows_deduplicatesIdsAndReturnsEmptyForInvalidArguments() {
        ProfileService profileService = mock(ProfileService.class);
        CommonAvailabilityService service = new CommonAvailabilityService(profileService);
        when(profileService.getProfilesByUserIds(List.of(1L))).thenReturn(List.of(
                profile(1L, slot(1, "08:00", "09:00"))
        ));

        List<CommonAvailabilityWindowDto> result =
                service.findCommonWindows(Arrays.asList(1L, 1L, null), MONDAY);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).matchedMemberCount()).isEqualTo(1);
        assertThat(result.get(0).totalMemberCount()).isEqualTo(1);
        assertThat(service.findCommonWindows(List.of(), MONDAY)).isEmpty();
        assertThat(service.findCommonWindows(List.of(1L), null)).isEmpty();
    }

    private ProfileViewDto profile(Long userId, AvailabilitySlotDto... slots) {
        return new ProfileViewDto(
                userId,
                "Sinh viên " + userId,
                "private" + userId + "@example.test",
                Role.STUDENT,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(slots),
                null
        );
    }

    private AvailabilitySlotDto slot(int day, String start, String end) {
        return new AvailabilitySlotDto(day, LocalTime.parse(start), LocalTime.parse(end));
    }
}
