package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import org.springframework.stereotype.Component;

@Component
public class AcademicLevelCriterion implements MatchCriterion {

    private static final int WEIGHT = 10;

    @Override
    public String name() {
        return "Trình độ";
    }

    @Override
    public int weight() {
        return WEIGHT;
    }

    @Override
    public MatchCriterionEvaluation evaluate(ProfileViewDto requester, ProfileViewDto candidate) {
        AcademicLevel requesterLevel = requester == null ? null : requester.academicLevel();
        AcademicLevel candidateLevel = candidate == null ? null : candidate.academicLevel();
        if (requesterLevel == null || candidateLevel == null) {
            return new MatchCriterionEvaluation(0.0, "Chưa đủ dữ liệu trình độ để so sánh.");
        }

        int distance = Math.abs(requesterLevel.ordinal() - candidateLevel.ordinal());
        double ratio = distance == 0 ? 1.0 : distance == 1 ? 0.5 : 0.0;
        String explanation = distance == 0
                ? "Hai bạn có cùng trình độ."
                : distance == 1
                ? "Trình độ của hai bạn liền kề."
                : "Trình độ của hai bạn cách nhau hai mức.";
        return new MatchCriterionEvaluation(ratio, explanation);
    }
}
