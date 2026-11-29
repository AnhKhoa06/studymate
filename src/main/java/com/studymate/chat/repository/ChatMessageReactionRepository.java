package com.studymate.chat.repository;

import com.studymate.chat.entity.ChatMessageReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ChatMessageReactionRepository extends JpaRepository<ChatMessageReaction, Long> {

    Optional<ChatMessageReaction> findByMessageIdAndUserId(Long messageId, Long userId);

    void deleteByMessageIdAndUserId(Long messageId, Long userId);

    @Query("SELECT r.messageId, r.reactionType, SUM(r.reactionCount) FROM ChatMessageReaction r WHERE r.messageId IN :messageIds GROUP BY r.messageId, r.reactionType")
    List<Object[]> countByMessageIdsGrouped(Iterable<Long> messageIds);

    @Query("SELECT r.messageId, r.reactionType FROM ChatMessageReaction r WHERE r.messageId IN :messageIds AND r.userId = :userId")
    List<Object[]> findUserReactions(Iterable<Long> messageIds, Long userId);

    @Query("SELECT r.reactionType, SUM(r.reactionCount) FROM ChatMessageReaction r WHERE r.messageId = :messageId GROUP BY r.reactionType")
    List<Object[]> countByMessageIdGrouped(Long messageId);
}
