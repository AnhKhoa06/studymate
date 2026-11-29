package com.studymate.chat.config;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.service.GroupService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bao mat WebSocket o tang kenh (ChannelInterceptor):
 * - Bat buoc dang nhap khi CONNECT, SUBSCRIBE, SEND
 * - Kiem tra quyen thanh vien nhom khi SUBSCRIBE /topic/groups/{id} hoac SEND /app/chat/{id}
 */
@Component
public class ChatChannelInterceptor implements ChannelInterceptor {

    private static final Pattern TOPIC_GROUP_PATTERN = Pattern.compile("^/topic/groups/(\\d+)(?:/typing|/events)?$");
    private static final Pattern APP_CHAT_PATTERN = Pattern.compile("^/app/chat/(\\d+)(?:/typing)?$");

    private final GroupService groupService;

    public ChatChannelInterceptor(GroupService groupService) {
        this.groupService = groupService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            requireUserId(accessor.getUser());
        } else if (command == StompCommand.SUBSCRIBE) {
            Long userId = requireUserId(accessor.getUser());
            Long groupId = extractGroupId(accessor.getDestination(), TOPIC_GROUP_PATTERN);
            if (groupId != null && !groupService.isGroupMember(userId, groupId)) {
                throw new AccessDeniedException("Bạn không có quyền đăng ký nghe kênh chat của nhóm này");
            }
        } else if (command == StompCommand.SEND) {
            Long userId = requireUserId(accessor.getUser());
            Long groupId = extractGroupId(accessor.getDestination(), APP_CHAT_PATTERN);
            if (groupId != null && !groupService.isGroupMember(userId, groupId)) {
                throw new AccessDeniedException("Bạn không có quyền gửi tin nhắn vào nhóm này");
            }
        }

        return message;
    }

    private Long requireUserId(Principal principal) {
        if (principal instanceof Authentication auth
                && auth.isAuthenticated()
                && auth.getPrincipal() instanceof CurrentUser currentUser) {
            return currentUser.getId();
        }
        throw new AccessDeniedException("Yêu cầu đăng nhập để sử dụng kênh realtime");
    }

    private Long extractGroupId(String destination, Pattern pattern) {
        if (destination == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(destination);
        if (matcher.matches()) {
            return Long.parseLong(matcher.group(1));
        }
        return null;
    }
}
