package com.studymate.chat.repository;

import com.studymate.chat.entity.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    Page<ChatMessage> findByGroupIdOrderBySentAtDesc(Long groupId, Pageable pageable);

    @Query("SELECT m FROM ChatMessage m WHERE m.groupId = :groupId AND TRIM(m.content) <> '' ORDER BY m.sentAt DESC")
    List<ChatMessage> findRecentTextMessages(@Param("groupId") Long groupId, Pageable pageable);
}
