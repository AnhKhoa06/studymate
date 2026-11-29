package com.studymate.chat.service;

import com.studymate.chat.dto.ChatMessageDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Map;

public interface ChatService {

    ChatMessageDto sendMessage(Long groupId, Long senderId, String content);

    ChatMessageDto sendMessage(Long groupId, Long senderId, String content, Long replyToId);

    ChatMessageDto sendImageMessage(Long groupId, Long senderId, String imageUrl);

    ChatMessageDto shareMessage(Long sourceMessageId, Long targetGroupId, Long senderId);

    void deleteMessage(Long messageId, Long userId);

    /** Thêm hoặc đổi reaction, trả về reaction counts mới */
    Map<String, Integer> addReaction(Long messageId, Long userId, String reactionType);

    /** Xóa toàn bộ reaction của user, trả về reaction counts mới */
    Map<String, Integer> removeReaction(Long messageId, Long userId);

    Page<ChatMessageDto> getHistory(Long groupId, Long viewerUserId, Pageable pageable);

    Long getMessageGroupId(Long messageId);
}
