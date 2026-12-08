package com.studymate.matching.dto;

import java.util.List;

public record MatchResultDto(
        Long candidateUserId,
        String fullName,
        String faculty,
        String className,
        int score,
        List<MatchCriterionScoreDto> criteria
) {
}
