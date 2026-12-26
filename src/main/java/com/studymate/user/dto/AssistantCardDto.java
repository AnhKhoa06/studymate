package com.studymate.user.dto;

public record AssistantCardDto(
        String title,
        String subtitle,
        String meta,
        String badge,
        AssistantActionDto action
) {
}
