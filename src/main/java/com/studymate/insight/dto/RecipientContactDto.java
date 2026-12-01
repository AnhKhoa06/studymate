package com.studymate.insight.dto;

public record RecipientContactDto(
        Long userId,
        String email,
        String fullName
) {
}
