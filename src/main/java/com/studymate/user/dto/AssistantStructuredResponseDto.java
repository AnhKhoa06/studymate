package com.studymate.user.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record AssistantStructuredResponseDto(
        AssistantIntent intent,
        String intentLabel,
        AssistantOutcome outcome,
        String answer,
        String notice,
        boolean fallbackUsed,
        boolean rateLimited,
        LocalDateTime createdAt,
        List<AssistantCardDto> cards,
        List<AssistantActionDto> actions,
        List<String> suggestions,
        Map<String, Object> extractedParams,
        List<String> checklistItems
) {
}
