package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.dto.SubjectDto;
import com.studymate.user.entity.Role;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SubjectOverlapCriterionTest {

    private final SubjectOverlapCriterion criterion = new SubjectOverlapCriterion();

    @Test
    void evaluate_usesCaseInsensitiveSubjectCodesAndJaccardRatio() {
        ProfileViewDto requester = profile(List.of(
                new SubjectDto(" CS101 ", "Lập trình"),
                new SubjectDto("MATH", "Toán")
        ), null, null);
        ProfileViewDto candidate = profile(List.of(
                new SubjectDto("cs101", "Lập trình cơ bản"),
                new SubjectDto("PHY", "Vật lý")
        ), null, null);

        MatchCriterionEvaluation result = criterion.evaluate(requester, candidate);

        assertThat(result.ratio()).isCloseTo(1.0 / 3.0, org.assertj.core.data.Offset.offset(0.0001));
        assertThat(result.explanation()).contains("1 môn chung", "3 môn khác nhau");
    }

    @Test
    void evaluate_returnsZeroWhenEitherProfileHasNoSubjects() {
        MatchCriterionEvaluation result = criterion.evaluate(
                profile(List.of(), null, null),
                profile(List.of(new SubjectDto("CS101", "Lập trình")), null, null)
        );

        assertThat(result.ratio()).isZero();
        assertThat(result.explanation()).contains("Chưa đủ dữ liệu");
    }

    private ProfileViewDto profile(List<SubjectDto> subjects,
                                   com.studymate.user.entity.AcademicLevel level,
                                   com.studymate.user.entity.StudyGoal goal) {
        return new ProfileViewDto(1L, "Sinh viên", "private@example.test", Role.STUDENT,
                null, null, level, goal, null, subjects, List.of(), null);
    }
}
