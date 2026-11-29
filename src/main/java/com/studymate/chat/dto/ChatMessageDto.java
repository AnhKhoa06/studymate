package com.studymate.chat.dto;

import java.time.LocalDateTime;

public record ChatMessageDto(
        Long id,
        Long groupId,
        Long senderId,
        String senderName,
        String content,
        LocalDateTime sentAt
) {
}
