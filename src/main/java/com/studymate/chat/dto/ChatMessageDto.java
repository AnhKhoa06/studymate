package com.studymate.chat.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record ChatMessageDto(
        Long id,
        Long groupId,
        Long senderId,
        String senderName,
        String content,
        String imageUrl,
        Long replyToId,
        String replyToSenderName,
        String replyToContent,
        Map<String, Integer> reactions,
        String currentUserReaction,
        LocalDateTime sentAt
) {
    /** Gửi tin nhắn thường (không có reaction) */
    public ChatMessageDto(Long id, Long groupId, Long senderId, String senderName,
                          String content, String imageUrl, LocalDateTime sentAt) {
        this(id, groupId, senderId, senderName, content, imageUrl, null, null, null, Map.of(), null, sentAt);
    }

    /** Gửi tin nhắn không có ảnh */
    public ChatMessageDto(Long id, Long groupId, Long senderId, String senderName,
                          String content, LocalDateTime sentAt) {
        this(id, groupId, senderId, senderName, content, null, null, null, null, Map.of(), null, sentAt);
    }
}
