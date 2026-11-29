package com.studymate.chat.service;

import com.studymate.chat.dto.ChatMessageDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ChatService {

    ChatMessageDto sendMessage(Long groupId, Long senderId, String content);

    Page<ChatMessageDto> getHistory(Long groupId, Long viewerUserId, Pageable pageable);
}
