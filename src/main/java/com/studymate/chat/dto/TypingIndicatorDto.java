package com.studymate.chat.dto;

public record TypingIndicatorDto(
        Long groupId,
        Long userId,
        String fullName
) {
}
