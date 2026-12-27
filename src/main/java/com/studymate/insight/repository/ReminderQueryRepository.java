package com.studymate.insight.repository;

import com.studymate.insight.dto.RecipientContactDto;
import com.studymate.insight.dto.UpcomingBookingReminderDto;
import com.studymate.insight.dto.WeeklyScheduleItemDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Truy vấn có tham số cho nhắc lịch và lịch tuần theo thành viên nhóm,
 * trả thẳng DTO và tránh N+1 query.
 */
@Repository
public class ReminderQueryRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReminderQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UpcomingBookingReminderDto> findUpcomingApprovedBookings(
            LocalDateTime windowStart,
            LocalDateTime windowEnd) {
        return jdbcTemplate.query(
                """
                SELECT
                    b.id AS booking_id,
                    r.code AS room_code,
                    r.building AS building,
                    b.group_id AS group_id,
                    COALESCE(g.name, CONCAT('Nhóm #', b.group_id)) AS group_name,
                    b.start_time AS start_time,
                    b.end_time AS end_time,
                    b.purpose AS purpose
                FROM bookings b
                INNER JOIN rooms r ON r.id = b.room_id
                LEFT JOIN study_groups g ON g.id = b.group_id
                WHERE b.status = 'APPROVED'
                  AND b.start_time >= ?
                  AND b.start_time <= ?
                ORDER BY b.start_time ASC, b.id ASC
                """,
                (rs, rowNum) -> new UpcomingBookingReminderDto(
                        rs.getLong("booking_id"),
                        rs.getString("room_code"),
                        rs.getString("building"),
                        rs.getLong("group_id"),
                        rs.getString("group_name"),
                        rs.getTimestamp("start_time").toLocalDateTime(),
                        rs.getTimestamp("end_time").toLocalDateTime(),
                        rs.getString("purpose")
                ),
                Timestamp.valueOf(windowStart),
                Timestamp.valueOf(windowEnd)
        );
    }

    public Map<Long, RecipientContactDto> findEnabledContactsByUserIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> uniqueIds = userIds.stream().distinct().toList();
        String placeholders = String.join(",", Collections.nCopies(uniqueIds.size(), "?"));
        String sql = "SELECT id, email, full_name FROM users WHERE enabled = TRUE AND id IN (" + placeholders + ")";

        List<RecipientContactDto> rows = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new RecipientContactDto(
                        rs.getLong("id"),
                        rs.getString("email"),
                        rs.getString("full_name")
                ),
                uniqueIds.toArray()
        );

        Map<Long, RecipientContactDto> result = new LinkedHashMap<>();
        for (RecipientContactDto contact : rows) {
            result.put(contact.userId(), contact);
        }
        return result;
    }

    public List<WeeklyScheduleItemDto> findWeeklyBookingsForUser(
            Long userId,
            LocalDateTime weekStart,
            LocalDateTime weekEndExclusive) {
        return findWeeklyBookingsByStatuses(
                userId, weekStart, weekEndExclusive, "'PENDING', 'APPROVED', 'CHECKED_IN', 'COMPLETED'");
    }

    public List<WeeklyScheduleItemDto> findAllWeeklyBookingsForUser(
            Long userId,
            LocalDateTime weekStart,
            LocalDateTime weekEndExclusive) {
        return findWeeklyBookingsByStatuses(
                userId, weekStart, weekEndExclusive,
                "'PENDING', 'APPROVED', 'CHECKED_IN', 'COMPLETED', 'NO_SHOW', 'CANCELLED', 'REJECTED'");
    }

    private List<WeeklyScheduleItemDto> findWeeklyBookingsByStatuses(
            Long userId,
            LocalDateTime weekStart,
            LocalDateTime weekEndExclusive,
            String statusInClause) {
        String sql = """
                SELECT
                    b.id AS booking_id,
                    r.id AS room_id,
                    r.code AS room_code,
                    r.building AS building,
                    g.id AS group_id,
                    g.name AS group_name,
                    g.subject_code AS subject_code,
                    b.start_time AS start_time,
                    b.end_time AS end_time,
                    b.purpose AS purpose,
                    b.status AS status
                FROM group_members gm
                INNER JOIN study_groups g ON g.id = gm.group_id
                INNER JOIN bookings b ON b.group_id = g.id
                INNER JOIN rooms r ON r.id = b.room_id
                WHERE gm.user_id = ?
                  AND b.start_time < ?
                  AND b.end_time > ?
                  AND b.status IN (""" + statusInClause + """
                )
                ORDER BY b.start_time ASC, b.id ASC
                """;
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new WeeklyScheduleItemDto(
                        rs.getLong("booking_id"),
                        rs.getLong("room_id"),
                        rs.getString("room_code"),
                        rs.getString("building"),
                        rs.getLong("group_id"),
                        rs.getString("group_name"),
                        rs.getString("subject_code"),
                        rs.getTimestamp("start_time").toLocalDateTime(),
                        rs.getTimestamp("end_time").toLocalDateTime(),
                        rs.getString("purpose"),
                        rs.getString("status")
                ),
                userId,
                Timestamp.valueOf(weekEndExclusive),
                Timestamp.valueOf(weekStart)
        );
    }
}
