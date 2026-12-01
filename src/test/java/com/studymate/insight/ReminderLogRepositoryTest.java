package com.studymate.insight;

import com.studymate.insight.entity.ReminderLog;
import com.studymate.insight.entity.ReminderStatus;
import com.studymate.insight.entity.ReminderType;
import com.studymate.insight.repository.ReminderLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ReminderLogRepositoryTest {

    @Autowired
    private ReminderLogRepository reminderLogRepository;

    @BeforeEach
    void setUp() {
        reminderLogRepository.deleteAll();
    }

    @Test
    @DisplayName("Kiểm tra tồn tại bản ghi chống gửi trùng và phân trang lịch sử nhắc")
    void existsAndPagination_workAsExpected() {
        LocalDateTime targetTime = LocalDateTime.of(2026, 12, 15, 14, 0);
        assertThat(reminderLogRepository.existsByBookingIdAndRecipientUserIdAndReminderTypeAndTargetStartTime(
                10L, 20L, ReminderType.BOOKING_UPCOMING, targetTime)).isFalse();

        reminderLogRepository.saveAndFlush(createLog(10L, 20L, targetTime, LocalDateTime.of(2026, 12, 15, 13, 10)));
        reminderLogRepository.saveAndFlush(createLog(11L, 20L, targetTime.plusHours(2), LocalDateTime.of(2026, 12, 15, 15, 10)));

        assertThat(reminderLogRepository.existsByBookingIdAndRecipientUserIdAndReminderTypeAndTargetStartTime(
                10L, 20L, ReminderType.BOOKING_UPCOMING, targetTime)).isTrue();

        Page<ReminderLog> page = reminderLogRepository.findByRecipientUserIdOrderBySentAtDesc(20L, PageRequest.of(0, 1));
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getBookingId()).isEqualTo(11L);
    }

    @Test
    @DisplayName("Ràng buộc uq_reminder_dedup chặn chèn trùng cùng booking, người nhận và giờ bắt đầu")
    void duplicateConstraint_rejectsDuplicateReminder() {
        LocalDateTime targetTime = LocalDateTime.of(2026, 12, 15, 14, 0);
        reminderLogRepository.saveAndFlush(createLog(10L, 20L, targetTime, LocalDateTime.of(2026, 12, 15, 13, 10)));

        ReminderLog duplicate = createLog(10L, 20L, targetTime, LocalDateTime.of(2026, 12, 15, 13, 15));
        assertThatThrownBy(() -> reminderLogRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private ReminderLog createLog(Long bookingId, Long userId, LocalDateTime targetStart, LocalDateTime sentAt) {
        ReminderLog log = new ReminderLog();
        log.setBookingId(bookingId);
        log.setRecipientUserId(userId);
        log.setReminderType(ReminderType.BOOKING_UPCOMING);
        log.setTargetStartTime(targetStart);
        log.setSentAt(sentAt);
        log.setStatus(ReminderStatus.SENT);
        return log;
    }
}
