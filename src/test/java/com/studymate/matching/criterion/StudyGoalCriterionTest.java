package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StudyGoalCriterionTest {

    private final StudyGoalCriterion criterion = new StudyGoalCriterion();

    @Test
    void evaluate_returnsFullScoreForSameGoalAndZeroForDifferentOrMissingGoal() {
        MatchCriterionEvaluation same = criterion.evaluate(profile(StudyGoal.PROJECT), profile(StudyGoal.PROJECT));
        MatchCriterionEvaluation different = criterion.evaluate(profile(StudyGoal.PROJECT), profile(StudyGoal.EXAM_PREP));
        MatchCriterionEvaluation missing = criterion.evaluate(profile(null), profile(StudyGoal.PROJECT));

        assertThat(same.ratio()).isEqualTo(1.0);
        assertThat(different.ratio()).isZero();
        assertThat(missing.ratio()).isZero();
    }

    private ProfileViewDto profile(StudyGoal goal) {
        return new ProfileViewDto(1L, "Sinh viên", "private@example.test", Role.STUDENT,
                null, null, null, goal, null, List.of(), List.of(), null);
    }
}
