package com.studymate.user.dto;

public record AssistantActionDto(
        String label,
        String url,
        String style
) {
    public static AssistantActionDto primary(String label, String url) {
        return new AssistantActionDto(label, url, "primary");
    }

    public static AssistantActionDto secondary(String label, String url) {
        return new AssistantActionDto(label, url, "secondary");
    }
}
