package com.studymate.matching.dto;

public record MatchCriterionScoreDto(
        String criterion,
        int score,
        int maxScore,
        String explanation
) {
}
