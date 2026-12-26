package com.studymate.room.service;

import com.studymate.room.dto.ReputationLogDto;
import com.studymate.room.entity.BookingReputation;
import com.studymate.room.entity.ReputationLog;
import com.studymate.room.repository.BookingReputationRepository;
import com.studymate.room.repository.ReputationLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReputationService {

    public static final int DEFAULT_SCORE = 100;
    public static final int MIN_SCORE = 0;
    public static final int MAX_SCORE = 100;
    public static final int MIN_BOOKING_SCORE = 50;

    public static final int REWARD_ON_TIME_COMPLETE = 2;
    public static final int PENALTY_NO_SHOW = -15;
    public static final int PENALTY_LATE_CANCEL = -5;

    private final BookingReputationRepository reputationRepository;
    private final ReputationLogRepository logRepository;

    public ReputationService(BookingReputationRepository reputationRepository,
                             ReputationLogRepository logRepository) {
        this.reputationRepository = reputationRepository;
        this.logRepository = logRepository;
    }

    @Transactional(readOnly = true)
    public int getScore(Long userId) {
        if (userId == null) {
            return DEFAULT_SCORE;
        }
        return reputationRepository.findById(userId)
                .map(BookingReputation::getScore)
                .orElse(DEFAULT_SCORE);
    }

    @Transactional(readOnly = true)
    public List<ReputationLogDto> getRecentLogs(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return logRepository.findRecentByUserId(userId).stream().limit(10).toList();
    }

    @Transactional(readOnly = true)
    public void assertEligibleForBooking(Long userId) {
        int score = getScore(userId);
        if (score < MIN_BOOKING_SCORE) {
            throw new LowReputationException(
                    "Điểm uy tín của bạn hiện là " + score + "/100 (dưới mức tối thiểu "
                            + MIN_BOOKING_SCORE + "), tạm thời bị hạn chế đặt phòng mới.");
        }
    }

    @Transactional
    public int adjustScore(Long userId, Long bookingId, int delta, String reason) {
        if (userId == null) {
            throw new IllegalArgumentException("Thiếu userId để cập nhật điểm uy tín");
        }
        LocalDateTime now = LocalDateTime.now();
        BookingReputation reputation = reputationRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> {
                    BookingReputation created = new BookingReputation();
                    created.setUserId(userId);
                    created.setScore(DEFAULT_SCORE);
                    created.setUpdatedAt(now);
                    return created;
                });

        int nextScore = Math.max(MIN_SCORE, Math.min(MAX_SCORE, reputation.getScore() + delta));
        reputation.setScore(nextScore);
        reputation.setUpdatedAt(now);
        reputationRepository.save(reputation);

        ReputationLog log = new ReputationLog();
        log.setUserId(userId);
        log.setBookingId(bookingId);
        log.setDelta(delta);
        log.setScoreAfter(nextScore);
        log.setReason(reason != null && !reason.isBlank() ? reason.trim() : "Cập nhật điểm uy tín");
        log.setCreatedAt(now);
        logRepository.save(log);

        return nextScore;
    }

    public static class LowReputationException extends RuntimeException {
        public LowReputationException(String message) {
            super(message);
        }
    }
}
