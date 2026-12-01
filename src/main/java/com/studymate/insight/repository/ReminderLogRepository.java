package com.studymate.insight.repository;

import com.studymate.insight.entity.ReminderLog;
import com.studymate.insight.entity.ReminderType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {

    boolean existsByBookingIdAndRecipientUserIdAndReminderTypeAndTargetStartTime(
            Long bookingId,
            Long recipientUserId,
            ReminderType reminderType,
            LocalDateTime targetStartTime
    );

    Page<ReminderLog> findByRecipientUserIdOrderBySentAtDesc(Long recipientUserId, Pageable pageable);
}
