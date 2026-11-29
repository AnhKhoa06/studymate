package com.studymate.chat.service;

import com.studymate.chat.dto.ChatMessageDto;
import com.studymate.chat.entity.ChatMessage;
import com.studymate.chat.repository.ChatMessageRepository;
import com.studymate.group.service.GroupService;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.ProfileService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class ChatServiceImpl implements ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final GroupService groupService;
    private final ProfileService profileService;

    public ChatServiceImpl(ChatMessageRepository chatMessageRepository,
                           GroupService groupService,
                           ProfileService profileService) {
        this.chatMessageRepository = chatMessageRepository;
        this.groupService = groupService;
        this.profileService = profileService;
    }

    @Override
    @Transactional
    public ChatMessageDto sendMessage(Long groupId, Long senderId, String content) {
        if (!groupService.isGroupMember(senderId, groupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới được gửi tin nhắn");
        }
        String trimmed = content != null ? content.trim() : "";
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Nội dung tin nhắn không được để trống");
        }
        if (trimmed.length() > 2000) {
            throw new IllegalArgumentException("Tin nhắn tối đa 2000 ký tự");
        }

        ChatMessage message = new ChatMessage();
        message.setGroupId(groupId);
        message.setSenderId(senderId);
        message.setContent(trimmed);
        message.setSentAt(LocalDateTime.now());

        ChatMessage saved = chatMessageRepository.save(message);
        String senderName = resolveUserName(senderId);

        return new ChatMessageDto(
                saved.getId(),
                saved.getGroupId(),
                saved.getSenderId(),
                senderName,
                saved.getContent(),
                saved.getSentAt()
        );
    }

    @Override
    public Page<ChatMessageDto> getHistory(Long groupId, Long viewerUserId, Pageable pageable) {
        if (!groupService.isGroupMember(viewerUserId, groupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới được xem lịch sử chat");
        }

        Page<ChatMessage> page = chatMessageRepository.findByGroupIdOrderBySentAtDesc(groupId, pageable);
        if (page.isEmpty()) {
            return page.map(m -> new ChatMessageDto(m.getId(), m.getGroupId(), m.getSenderId(), "", m.getContent(), m.getSentAt()));
        }

        Set<Long> senderIds = new LinkedHashSet<>();
        page.getContent().forEach(m -> senderIds.add(m.getSenderId()));
        Map<Long, String> names = loadUserNames(senderIds);

        return page.map(m -> new ChatMessageDto(
                m.getId(),
                m.getGroupId(),
                m.getSenderId(),
                names.getOrDefault(m.getSenderId(), "Sinh viên #" + m.getSenderId()),
                m.getContent(),
                m.getSentAt()
        ));
    }

    private String resolveUserName(Long userId) {
        try {
            return profileService.getProfileForUser(userId).fullName();
        } catch (IllegalArgumentException ex) {
            return "Sinh viên #" + userId;
        }
    }

    private Map<Long, String> loadUserNames(Set<Long> userIds) {
        Map<Long, String> result = new HashMap<>();
        for (ProfileViewDto dto : profileService.getProfilesByUserIds(userIds)) {
            result.put(dto.userId(), dto.fullName());
        }
        for (Long uid : userIds) {
            if (!result.containsKey(uid)) {
                result.put(uid, resolveUserName(uid));
            }
        }
        return result;
    }
}
