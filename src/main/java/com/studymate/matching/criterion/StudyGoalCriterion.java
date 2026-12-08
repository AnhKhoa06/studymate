package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;
import org.springframework.stereotype.Component;

@Component
public class StudyGoalCriterion implements MatchCriterion {

    private static final int WEIGHT = 20;

    @Override
    public String name() {
        return "Mục tiêu học tập";
    }

    @Override
    public int weight() {
        return WEIGHT;
    }

    @Override
    public MatchCriterionEvaluation evaluate(ProfileViewDto requester, ProfileViewDto candidate) {
        if (requester == null || candidate == null
                || requester.studyGoal() == null || candidate.studyGoal() == null) {
            return new MatchCriterionEvaluation(0.0, "Chưa đủ dữ liệu mục tiêu học tập để so sánh.");
        }
        boolean matches = requester.studyGoal() == candidate.studyGoal();
        return new MatchCriterionEvaluation(
                matches ? 1.0 : 0.0,
                matches ? "Hai bạn có cùng mục tiêu học tập." : "Hai bạn có mục tiêu học tập khác nhau."
        );
    }
}
