package com.studymate.chat.controller;

import com.studymate.chat.dto.ChatMessageDto;
import com.studymate.chat.dto.ChatSendRequest;
import com.studymate.chat.dto.TypingIndicatorDto;
import com.studymate.chat.service.ChatService;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.service.GroupService;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class ChatStompController {

    private final ChatService chatService;
    private final GroupService groupService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatStompController(ChatService chatService,
                               GroupService groupService,
                               SimpMessagingTemplate messagingTemplate) {
        this.chatService = chatService;
        this.groupService = groupService;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/chat/{groupId}")
    public void handleMessage(@DestinationVariable("groupId") Long groupId,
                              @Payload ChatSendRequest payload,
                              Principal principal) {
        CurrentUser currentUser = requireCurrentUser(principal);
        ChatMessageDto saved = chatService.sendMessage(groupId, currentUser.getId(), payload.getContent(), payload.getReplyToId());
        messagingTemplate.convertAndSend("/topic/groups/" + groupId, saved);
    }

    @MessageMapping("/chat/{groupId}/typing")
    public void handleTyping(@DestinationVariable("groupId") Long groupId,
                             Principal principal) {
        CurrentUser currentUser = requireCurrentUser(principal);
        if (!groupService.isGroupMember(currentUser.getId(), groupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới được gửi trạng thái đang gõ");
        }
        TypingIndicatorDto typing = new TypingIndicatorDto(groupId, currentUser.getId(), currentUser.getFullName());
        messagingTemplate.convertAndSend("/topic/groups/" + groupId + "/typing", typing);
    }

    private CurrentUser requireCurrentUser(Principal principal) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof CurrentUser currentUser) {
            return currentUser;
        }
        throw new AccessDeniedException("Chưa đăng nhập");
    }
}
