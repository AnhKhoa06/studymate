package com.studymate.chat;

import com.studymate.chat.config.ChatChannelInterceptor;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.service.GroupService;
import com.studymate.user.entity.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatChannelInterceptorTest {

    @Mock
    private GroupService groupService;

    @InjectMocks
    private ChatChannelInterceptor interceptor;

    private final MessageChannel dummyChannel = mock(MessageChannel.class);

    @Test
    @DisplayName("CONNECT chua dang nhap bi tu choi AccessDeniedException")
    void connectWithoutUser_throwsAccessDenied() {
        Message<byte[]> msg = createStompMessage(StompCommand.CONNECT, null, null);

        assertThatThrownBy(() -> interceptor.preSend(msg, dummyChannel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("SUBSCRIBE kenh nhom khac (khong phai thanh vien) bi chan o tang kenh")
    void subscribeNonMember_throwsAccessDenied() {
        UsernamePasswordAuthenticationToken auth = authFor(99L);
        when(groupService.isGroupMember(99L, 10L)).thenReturn(false);

        Message<byte[]> msg = createStompMessage(StompCommand.SUBSCRIBE, "/topic/groups/10", auth);

        assertThatThrownBy(() -> interceptor.preSend(msg, dummyChannel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("SUBSCRIBE kenh nhom cua minh duoc phep")
    void subscribeMember_allowed() {
        UsernamePasswordAuthenticationToken auth = authFor(1L);
        when(groupService.isGroupMember(1L, 10L)).thenReturn(true);

        Message<byte[]> msg = createStompMessage(StompCommand.SUBSCRIBE, "/topic/groups/10", auth);

        assertThat(interceptor.preSend(msg, dummyChannel)).isNotNull();
    }

    @Test
    @DisplayName("SEND tin nhan vao nhom khac (khong phai thanh vien) bi chan o tang kenh")
    void sendNonMember_throwsAccessDenied() {
        UsernamePasswordAuthenticationToken auth = authFor(99L);
        when(groupService.isGroupMember(99L, 10L)).thenReturn(false);

        Message<byte[]> msg = createStompMessage(StompCommand.SEND, "/app/chat/10", auth);

        assertThatThrownBy(() -> interceptor.preSend(msg, dummyChannel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("SEND tin nhan vao nhom cua minh duoc phep")
    void sendMember_allowed() {
        UsernamePasswordAuthenticationToken auth = authFor(1L);
        when(groupService.isGroupMember(1L, 10L)).thenReturn(true);

        Message<byte[]> msg = createStompMessage(StompCommand.SEND, "/app/chat/10", auth);

        assertThat(interceptor.preSend(msg, dummyChannel)).isNotNull();
    }

    private Message<byte[]> createStompMessage(StompCommand command,
                                               String destination,
                                               UsernamePasswordAuthenticationToken auth) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        if (destination != null) {
            accessor.setDestination(destination);
        }
        if (auth != null) {
            accessor.setUser(auth);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private UsernamePasswordAuthenticationToken authFor(Long userId) {
        CurrentUser cu = new CurrentUser(
                userId,
                "u" + userId + "@studymate.test",
                "hash",
                "User " + userId,
                Role.STUDENT,
                true,
                true,
                List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))
        );
        return new UsernamePasswordAuthenticationToken(cu, null, cu.getAuthorities());
    }
}
