package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.Role;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AcademicLevelCriterionTest {

    private final AcademicLevelCriterion criterion = new AcademicLevelCriterion();

    @Test
    void evaluate_scoresSameAdjacentAndDistantLevels() {
        MatchCriterionEvaluation same = criterion.evaluate(
                profile(AcademicLevel.INTERMEDIATE), profile(AcademicLevel.INTERMEDIATE));
        MatchCriterionEvaluation adjacent = criterion.evaluate(
                profile(AcademicLevel.BEGINNER), profile(AcademicLevel.INTERMEDIATE));
        MatchCriterionEvaluation distant = criterion.evaluate(
                profile(AcademicLevel.BEGINNER), profile(AcademicLevel.ADVANCED));
        MatchCriterionEvaluation missing = criterion.evaluate(profile(null), profile(AcademicLevel.ADVANCED));

        assertThat(same.ratio()).isEqualTo(1.0);
        assertThat(adjacent.ratio()).isEqualTo(0.5);
        assertThat(distant.ratio()).isZero();
        assertThat(missing.ratio()).isZero();
    }

    private ProfileViewDto profile(AcademicLevel level) {
        return new ProfileViewDto(1L, "Sinh viên", "private@example.test", Role.STUDENT,
                null, null, level, null, null, List.of(), List.of(), null);
    }
}
