package com.studymate.chat.service;

import com.studymate.chat.dto.ChatMessageDto;
import com.studymate.chat.entity.ChatMessage;
import com.studymate.chat.entity.ChatMessageReaction;
import com.studymate.chat.repository.ChatMessageReactionRepository;
import com.studymate.chat.repository.ChatMessageRepository;
import com.studymate.group.service.GroupService;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.ProfileService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class ChatServiceImpl implements ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final ChatMessageReactionRepository reactionRepository;
    private final GroupService groupService;
    private final ProfileService profileService;

    public ChatServiceImpl(ChatMessageRepository chatMessageRepository,
                           ChatMessageReactionRepository reactionRepository,
                           GroupService groupService,
                           ProfileService profileService) {
        this.chatMessageRepository = chatMessageRepository;
        this.reactionRepository = reactionRepository;
        this.groupService = groupService;
        this.profileService = profileService;
    }

    @Override
    @Transactional
    public ChatMessageDto sendMessage(Long groupId, Long senderId, String content) {
        return sendMessage(groupId, senderId, content, null);
    }

    @Override
    @Transactional
    public ChatMessageDto sendMessage(Long groupId, Long senderId, String content, Long replyToId) {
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
        message.setReplyToId(replyToId);
        message.setSentAt(LocalDateTime.now());

        ChatMessage saved = chatMessageRepository.save(message);
        String senderName = resolveUserName(senderId);

        String replyToSenderName = null;
        String replyToContent = null;
        if (replyToId != null) {
            Optional<ChatMessage> replyTo = chatMessageRepository.findById(replyToId);
            if (replyTo.isPresent()) {
                ChatMessage original = replyTo.get();
                replyToSenderName = resolveUserName(original.getSenderId());
                replyToContent = original.getImageUrl() != null && !original.getImageUrl().isBlank()
                        ? "[Hình ảnh]" : original.getContent();
            }
        }

        return new ChatMessageDto(
                saved.getId(), saved.getGroupId(), saved.getSenderId(), senderName,
                saved.getContent(), saved.getImageUrl(),
                saved.getReplyToId(), replyToSenderName, replyToContent,
                Map.of(), null, saved.getSentAt()
        );
    }

    @Override
    @Transactional
    public ChatMessageDto sendImageMessage(Long groupId, Long senderId, String imageUrl) {
        if (!groupService.isGroupMember(senderId, groupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới được gửi ảnh");
        }
        String cleanUrl = imageUrl != null ? imageUrl.trim() : "";
        if (cleanUrl.isEmpty() || cleanUrl.length() > 500) {
            throw new IllegalArgumentException("Đường dẫn ảnh không hợp lệ");
        }

        ChatMessage message = new ChatMessage();
        message.setGroupId(groupId);
        message.setSenderId(senderId);
        message.setContent("");
        message.setImageUrl(cleanUrl);
        message.setSentAt(LocalDateTime.now());

        ChatMessage saved = chatMessageRepository.save(message);
        String senderName = resolveUserName(senderId);

        return new ChatMessageDto(
                saved.getId(), saved.getGroupId(), saved.getSenderId(), senderName,
                saved.getContent(), saved.getImageUrl(),
                null, null, null, Map.of(), null, saved.getSentAt()
        );
    }

    @Override
    @Transactional
    public ChatMessageDto shareMessage(Long sourceMessageId, Long targetGroupId, Long senderId) {
        ChatMessage source = chatMessageRepository.findById(sourceMessageId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tin nhắn cần chia sẻ"));
        if (!groupService.isGroupMember(senderId, source.getGroupId())) {
            throw new AccessDeniedException("Bạn không có quyền truy cập tin nhắn này");
        }
        if (!groupService.isGroupMember(senderId, targetGroupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm đích mới được chia sẻ tới nhóm đó");
        }

        if (source.getImageUrl() != null && !source.getImageUrl().isBlank()) {
            return sendImageMessage(targetGroupId, senderId, source.getImageUrl());
        } else {
            return sendMessage(targetGroupId, senderId, source.getContent());
        }
    }

    @Override
    @Transactional
    public void deleteMessage(Long messageId, Long userId) {
        ChatMessage message = chatMessageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tin nhắn"));
        if (!message.getSenderId().equals(userId)) {
            throw new AccessDeniedException("Bạn chỉ có thể xóa tin nhắn của chính mình");
        }
        chatMessageRepository.delete(message);
    }

    @Override
    @Transactional
    public Map<String, Integer> addReaction(Long messageId, Long userId, String reactionType) {
        chatMessageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tin nhắn"));

        Optional<ChatMessageReaction> existing = reactionRepository.findByMessageIdAndUserId(messageId, userId);
        if (existing.isPresent()) {
            ChatMessageReaction r = existing.get();
            if (r.getReactionType().equals(reactionType)) {
                // Trùng emoji → tăng số lượng (spam reaction)
                r.setReactionCount(r.getReactionCount() + 1);
            } else {
                // Khác emoji → đổi sang emoji mới và đặt lại count = 1
                r.setReactionType(reactionType);
                r.setReactionCount(1);
            }
            r.setCreatedAt(LocalDateTime.now());
            reactionRepository.save(r);
        } else {
            ChatMessageReaction reaction = new ChatMessageReaction();
            reaction.setMessageId(messageId);
            reaction.setUserId(userId);
            reaction.setReactionType(reactionType);
            reaction.setReactionCount(1);
            reaction.setCreatedAt(LocalDateTime.now());
            reactionRepository.save(reaction);
        }

        return loadReactionCounts(messageId);
    }

    @Override
    @Transactional
    public Map<String, Integer> removeReaction(Long messageId, Long userId) {
        reactionRepository.deleteByMessageIdAndUserId(messageId, userId);
        return loadReactionCounts(messageId);
    }

    @Override
    public Page<ChatMessageDto> getHistory(Long groupId, Long viewerUserId, Pageable pageable) {
        if (!groupService.isGroupMember(viewerUserId, groupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới được xem lịch sử chat");
        }

        Page<ChatMessage> page = chatMessageRepository.findByGroupIdOrderBySentAtDesc(groupId, pageable);
        if (page.isEmpty()) {
            return page.map(m -> new ChatMessageDto(
                    m.getId(), m.getGroupId(), m.getSenderId(), "", m.getContent(), m.getImageUrl(), m.getSentAt()));
        }

        // Thu thập sender names
        Set<Long> senderIds = new LinkedHashSet<>();
        page.getContent().forEach(m -> senderIds.add(m.getSenderId()));
        Map<Long, String> names = loadUserNames(senderIds);

        // Thu thập reply info
        Set<Long> replyIds = new LinkedHashSet<>();
        page.getContent().forEach(m -> { if (m.getReplyToId() != null) replyIds.add(m.getReplyToId()); });
        Map<Long, ChatMessage> replyMessages = new HashMap<>();
        if (!replyIds.isEmpty()) {
            chatMessageRepository.findAllById(replyIds).forEach(m -> replyMessages.put(m.getId(), m));
            replyMessages.values().forEach(m -> senderIds.add(m.getSenderId()));
            names = loadUserNames(senderIds);
        }

        // Thu thập reactions (grouped by message + type)
        List<Long> messageIds = page.getContent().stream().map(ChatMessage::getId).toList();
        Map<Long, Map<String, Integer>> reactionsByMsg = new HashMap<>();
        for (Object[] row : reactionRepository.countByMessageIdsGrouped(messageIds)) {
            Long msgId = (Long) row[0];
            String type = (String) row[1];
            int count = ((Number) row[2]).intValue();
            reactionsByMsg.computeIfAbsent(msgId, k -> new LinkedHashMap<>()).put(type, count);
        }

        // Reaction của viewer
        Map<Long, String> viewerReactions = new HashMap<>();
        for (Object[] row : reactionRepository.findUserReactions(messageIds, viewerUserId)) {
            viewerReactions.put((Long) row[0], (String) row[1]);
        }

        final Map<Long, String> finalNames = names;
        return page.map(m -> {
            String replyToSenderName = null;
            String replyToContent = null;
            if (m.getReplyToId() != null && replyMessages.containsKey(m.getReplyToId())) {
                ChatMessage orig = replyMessages.get(m.getReplyToId());
                replyToSenderName = finalNames.getOrDefault(orig.getSenderId(), "Sinh viên #" + orig.getSenderId());
                replyToContent = orig.getImageUrl() != null && !orig.getImageUrl().isBlank()
                        ? "[Hình ảnh]" : orig.getContent();
            }

            return new ChatMessageDto(
                    m.getId(), m.getGroupId(), m.getSenderId(),
                    finalNames.getOrDefault(m.getSenderId(), "Sinh viên #" + m.getSenderId()),
                    m.getContent(), m.getImageUrl(),
                    m.getReplyToId(), replyToSenderName, replyToContent,
                    reactionsByMsg.getOrDefault(m.getId(), Map.of()),
                    viewerReactions.get(m.getId()),
                    m.getSentAt()
            );
        });
    }

    @Override
    public List<String> getRecentTextMessagesForSummary(Long groupId, Long viewerUserId, int limit) {
        if (!groupService.isGroupMember(viewerUserId, groupId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới được tóm tắt lịch sử chat");
        }
        int safeLimit = Math.max(1, Math.min(limit, 40));
        List<ChatMessage> recent = chatMessageRepository.findRecentTextMessages(groupId, PageRequest.of(0, safeLimit));
        if (recent.isEmpty()) {
            return List.of();
        }
        Set<Long> senderIds = new LinkedHashSet<>();
        recent.forEach(m -> senderIds.add(m.getSenderId()));
        Map<Long, String> names = loadUserNames(senderIds);

        List<ChatMessage> chronological = new ArrayList<>(recent);
        Collections.reverse(chronological);

        List<String> lines = new ArrayList<>(chronological.size());
        for (ChatMessage m : chronological) {
            String text = m.getContent() != null ? m.getContent().trim() : "";
            if (!text.isEmpty()) {
                String sender = names.getOrDefault(m.getSenderId(), "Sinh viên #" + m.getSenderId());
                lines.add(sender + ": " + text);
            }
        }
        return lines;
    }

    @Override
    public Long getMessageGroupId(Long messageId) {
        return chatMessageRepository.findById(messageId)
                .map(ChatMessage::getGroupId)
                .orElse(null);
    }

    private Map<String, Integer> loadReactionCounts(Long messageId) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Object[] row : reactionRepository.countByMessageIdGrouped(messageId)) {
            result.put((String) row[0], ((Number) row[1]).intValue());
        }
        return result;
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
