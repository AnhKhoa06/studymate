package com.studymate.matching.service;

import com.studymate.matching.criterion.AcademicLevelCriterion;
import com.studymate.matching.criterion.AvailabilityOverlapCriterion;
import com.studymate.matching.criterion.MatchCriterion;
import com.studymate.matching.criterion.MatchCriterionEvaluation;
import com.studymate.matching.criterion.StudyGoalCriterion;
import com.studymate.matching.criterion.SubjectOverlapCriterion;
import com.studymate.matching.dto.MatchResultDto;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.dto.SubjectDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MatchServiceTest {

    private final MatchService matchService = new MatchService(List.of(
            new SubjectOverlapCriterion(),
            new AvailabilityOverlapCriterion(),
            new StudyGoalCriterion(),
            new AcademicLevelCriterion()
    ));

    @Test
    void calculateMatch_returnsWeightedScoreAndCriterionBreakdownWithoutContactDetails() {
        ProfileViewDto requester = profile(
                1L, "Người tìm", "requester@example.test", AcademicLevel.BEGINNER, StudyGoal.PROJECT,
                List.of(new SubjectDto("CS101", "Lập trình"), new SubjectDto("MATH", "Toán")),
                List.of(slot(1, "08:00", "10:00"))
        );
        ProfileViewDto candidate = profile(
                2L, "Ứng viên", "candidate@example.test", AcademicLevel.INTERMEDIATE, StudyGoal.EXAM_PREP,
                List.of(new SubjectDto("CS101", "Lập trình"), new SubjectDto("PHY", "Vật lý")),
                List.of(slot(1, "08:00", "10:00"))
        );

        MatchResultDto result = matchService.calculateMatch(requester, candidate);

        assertThat(result.candidateUserId()).isEqualTo(2L);
        assertThat(result.fullName()).isEqualTo("Ứng viên");
        assertThat(result.score()).isEqualTo(48);
        assertThat(result.criteria()).hasSize(4);
        assertThat(result.criteria()).extracting("criterion")
                .containsExactly("Giờ rảnh chung", "Môn học chung", "Mục tiêu học tập", "Trình độ");
        assertThat(result.criteria()).extracting("maxScore")
                .containsExactly(30, 40, 20, 10);
        assertThat(result.criteria()).extracting("score")
                .containsExactly(30, 13, 0, 5);
        assertThat(result.criteria().stream().mapToInt(detail -> detail.score()).sum())
                .isEqualTo(result.score());
    }

    @Test
    void calculateMatch_allocatesExactlyOneHundredPointsWhenWeightsDoNotInitiallySumToOneHundred() {
        MatchCriterion first = fixedCriterion("A", 1, 0.5);
        MatchCriterion second = fixedCriterion("B", 2, 1.0);
        MatchCriterion third = fixedCriterion("C", 2, 1.0);
        MatchService service = new MatchService(List.of(first, second, third));

        MatchResultDto result = service.calculateMatch(profile(1L, "A", null, null, null, List.of(), List.of()),
                profile(2L, "B", null, null, null, List.of(), List.of()));

        assertThat(result.criteria()).extracting("maxScore")
                .containsExactly(20, 40, 40);
        assertThat(result.criteria().stream().mapToInt(detail -> detail.maxScore()).sum()).isEqualTo(100);
        assertThat(result.score()).isEqualTo(90);
    }

    private MatchCriterion fixedCriterion(String name, int weight, double ratio) {
        return new MatchCriterion() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int weight() {
                return weight;
            }

            @Override
            public MatchCriterionEvaluation evaluate(ProfileViewDto requester, ProfileViewDto candidate) {
                return new MatchCriterionEvaluation(ratio, "Đã kiểm tra.");
            }
        };
    }

    private ProfileViewDto profile(Long id, String name, String email,
                                   AcademicLevel level, StudyGoal goal,
                                   List<SubjectDto> subjects, List<AvailabilitySlotDto> slots) {
        return new ProfileViewDto(id, name, email, Role.STUDENT,
                "Công nghệ thông tin", "D22", level, goal, null, subjects, slots, null);
    }

    private AvailabilitySlotDto slot(int day, String start, String end) {
        return new AvailabilitySlotDto(day, LocalTime.parse(start), LocalTime.parse(end));
    }
}
