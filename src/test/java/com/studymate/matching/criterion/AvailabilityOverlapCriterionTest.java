package com.studymate.matching.criterion;

import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.Role;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class AvailabilityOverlapCriterionTest {

    private final AvailabilityOverlapCriterion criterion = new AvailabilityOverlapCriterion();

    @Test
    void evaluate_calculatesWeeklyIntersectionOverUnion() {
        ProfileViewDto requester = profile(List.of(
                slot(1, "08:00", "10:00"),
                slot(2, "08:00", "09:00")
        ));
        ProfileViewDto candidate = profile(List.of(
                slot(1, "09:00", "11:00"),
                slot(2, "07:30", "09:30")
        ));

        MatchCriterionEvaluation result = criterion.evaluate(requester, candidate);

        assertThat(result.ratio()).isCloseTo(0.4, offset(0.0001));
        assertThat(result.explanation()).contains("120 phút trùng", "300 phút");
    }

    @Test
    void evaluate_mergesOverlappingAndAdjacentSlotsBeforeCalculating() {
        ProfileViewDto requester = profile(List.of(
                slot(1, "08:00", "09:00"),
                slot(1, "09:00", "10:30"),
                slot(1, "10:00", "11:00")
        ));
        ProfileViewDto candidate = profile(List.of(slot(1, "08:30", "10:00")));

        MatchCriterionEvaluation result = criterion.evaluate(requester, candidate);

        assertThat(result.ratio()).isCloseTo(0.5, offset(0.0001));
        assertThat(result.explanation()).contains("90 phút trùng", "180 phút");
    }

    @Test
    void evaluate_returnsZeroForNonOverlappingOrMissingSchedules() {
        MatchCriterionEvaluation noOverlap = criterion.evaluate(
                profile(List.of(slot(1, "08:00", "09:00"))),
                profile(List.of(slot(2, "08:00", "09:00")))
        );
        MatchCriterionEvaluation missing = criterion.evaluate(profile(List.of()), profile(List.of()));

        assertThat(noOverlap.ratio()).isZero();
        assertThat(missing.ratio()).isZero();
        assertThat(missing.explanation()).contains("Chưa đủ dữ liệu");
    }

    private ProfileViewDto profile(List<AvailabilitySlotDto> slots) {
        return new ProfileViewDto(1L, "Sinh viên", "private@example.test", Role.STUDENT,
                null, null, null, null, null, List.of(), slots, null);
    }

    private AvailabilitySlotDto slot(int day, String start, String end) {
        return new AvailabilitySlotDto(day, LocalTime.parse(start), LocalTime.parse(end));
    }
}
