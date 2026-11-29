package com.studymate.chat.dto;

import com.studymate.chat.entity.NotificationType;

import java.time.LocalDateTime;

public record NotificationDto(
        Long id,
        NotificationType type,
        String title,
        String body,
        String link,
        boolean read,
        LocalDateTime createdAt
) {
}
