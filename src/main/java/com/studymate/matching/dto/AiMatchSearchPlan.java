package com.studymate.matching.dto;

import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.StudyGoal;

import java.util.List;

public record AiMatchSearchPlan(
        String faculty,
        String subject,
        StudyGoal preferredGoal,
        AcademicLevel preferredLevel,
        List<Integer> preferredDays,
        String summary,
        boolean usedFallback,
        boolean rateLimited
) {
    public static AiMatchSearchPlan empty() {
        return new AiMatchSearchPlan("", "", null, null, List.of(), "", false, false);
    }
}
