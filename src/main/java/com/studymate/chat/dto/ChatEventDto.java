package com.studymate.chat.dto;

import java.util.Map;

/**
 * Sự kiện realtime gửi qua WebSocket cho xóa tin nhắn / cập nhật reaction.
 */
public record ChatEventDto(
        String type,
        Long messageId,
        Long groupId,
        Map<String, Integer> reactions,
        Long actorUserId,
        String actorReaction
) {
    public static ChatEventDto deleted(Long messageId, Long groupId) {
        return new ChatEventDto("DELETED", messageId, groupId, Map.of(), null, null);
    }

    public static ChatEventDto reaction(Long messageId, Long groupId,
                                         Map<String, Integer> reactions,
                                         Long actorUserId, String actorReaction) {
        return new ChatEventDto("REACTION", messageId, groupId, reactions, actorUserId, actorReaction);
    }
}
