package com.studymate.matching.dto;

import java.util.List;

public record MatchResultDto(
        Long candidateUserId,
        String fullName,
        String faculty,
        String className,
        int score,
        List<MatchCriterionScoreDto> criteria,
        String academicLevelLabel,
        String studyGoalLabel,
        List<String> subjects,
        List<String> availabilitySlots,
        String bio
) {
    public MatchResultDto(
            Long candidateUserId,
            String fullName,
            String faculty,
            String className,
            int score,
            List<MatchCriterionScoreDto> criteria
    ) {
        this(candidateUserId, fullName, faculty, className, score, criteria, null, null, List.of(), List.of(), null);
    }
}
