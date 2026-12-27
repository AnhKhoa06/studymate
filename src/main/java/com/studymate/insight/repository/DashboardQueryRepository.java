package com.studymate.insight.repository;

import com.studymate.insight.dto.DashboardSummaryDto;
import com.studymate.insight.dto.PeakHourStatDto;
import com.studymate.insight.dto.RoomUtilizationDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Truy vấn SQL tổng hợp trực tiếp trả DTO cho dashboard MANAGER,
 * tránh tải entity và tránh phát sinh truy vấn N+1.
 */
@Repository
public class DashboardQueryRepository {

    // Quy ước khung hoạt động chuẩn mỗi ngày: 12 giờ (720 phút/phòng/ngày)
    private static final long DAILY_OPERATING_MINUTES = 12L * 60L;

    private static final RowMapper<RoomUtilizationDto> ROOM_UTILIZATION_MAPPER = (rs, rowNum) ->
            new RoomUtilizationDto(
                    rs.getLong("room_id"),
                    rs.getString("room_code"),
                    rs.getString("building"),
                    rs.getInt("capacity"),
                    rs.getString("status"),
                    rs.getLong("booking_count"),
                    rs.getLong("abandoned_count")
            );

    private final JdbcTemplate jdbcTemplate;

    public DashboardQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public DashboardSummaryDto fetchSummary(int days, LocalDateTime rangeStart, LocalDateTime rangeEnd) {
        Timestamp startTs = Timestamp.valueOf(rangeStart);
        Timestamp endTs = Timestamp.valueOf(rangeEnd);

        RoomCounts roomCounts = jdbcTemplate.queryForObject(
                """
                SELECT
                    COUNT(*) AS total_rooms,
                    COALESCE(SUM(CASE WHEN status = 'AVAILABLE' THEN 1 ELSE 0 END), 0) AS available_rooms
                FROM rooms
                """,
                (rs, rowNum) -> new RoomCounts(
                        rs.getLong("total_rooms"),
                        rs.getLong("available_rooms")
                )
        );

        BookingCounts bookingCounts = jdbcTemplate.queryForObject(
                """
                SELECT
                    COUNT(*) AS total_bookings,
                    COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_bookings,
                    COALESCE(SUM(CASE WHEN status = 'APPROVED' THEN 1 ELSE 0 END), 0) AS approved_bookings,
                    COALESCE(SUM(CASE WHEN status = 'CHECKED_IN' THEN 1 ELSE 0 END), 0) AS checked_in_bookings,
                    COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_bookings,
                    COALESCE(SUM(CASE WHEN status = 'REJECTED' THEN 1 ELSE 0 END), 0) AS rejected_bookings,
                    COALESCE(SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END), 0) AS cancelled_bookings,
                    COALESCE(SUM(CASE WHEN status = 'NO_SHOW' THEN 1 ELSE 0 END), 0) AS no_show_bookings
                FROM bookings
                WHERE start_time >= ? AND start_time < ?
                """,
                (rs, rowNum) -> new BookingCounts(
                        rs.getLong("total_bookings"),
                        rs.getLong("pending_bookings"),
                        rs.getLong("approved_bookings"),
                        rs.getLong("checked_in_bookings"),
                        rs.getLong("completed_bookings"),
                        rs.getLong("rejected_bookings"),
                        rs.getLong("cancelled_bookings"),
                        rs.getLong("no_show_bookings")
                ),
                startTs,
                endTs
        );

        Long occupiedMinutesObj = jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(
                    SUM(TIMESTAMPDIFF(MINUTE, GREATEST(b.start_time, ?), LEAST(b.end_time, ?))),
                    0
                )
                FROM bookings b
                INNER JOIN rooms r ON r.id = b.room_id
                WHERE r.status = 'AVAILABLE'
                  AND b.status IN ('APPROVED', 'CHECKED_IN', 'COMPLETED')
                  AND b.end_time > ? AND b.start_time < ?
                """,
                Long.class,
                startTs,
                endTs,
                startTs,
                endTs
        );

        long totalRooms = roomCounts != null ? roomCounts.totalRooms() : 0L;
        long availableRooms = roomCounts != null ? roomCounts.availableRooms() : 0L;
        long occupiedMinutes = occupiedMinutesObj != null ? occupiedMinutesObj : 0L;
        double occupancyRate = calculateOccupancyRate(occupiedMinutes, availableRooms, days);

        BookingCounts safeCounts = bookingCounts != null
                ? bookingCounts
                : new BookingCounts(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L);

        return new DashboardSummaryDto(
                days,
                totalRooms,
                availableRooms,
                safeCounts.totalBookings(),
                safeCounts.pendingBookings(),
                safeCounts.approvedBookings(),
                safeCounts.checkedInBookings(),
                safeCounts.completedBookings(),
                safeCounts.rejectedBookings(),
                safeCounts.cancelledBookings(),
                safeCounts.noShowBookings(),
                occupancyRate
        );
    }

    public List<PeakHourStatDto> findPeakHours(LocalDateTime rangeStart, LocalDateTime rangeEnd) {
        return jdbcTemplate.query(
                """
                SELECT HOUR(start_time) AS booking_hour, COUNT(*) AS booking_count
                FROM bookings
                WHERE start_time >= ? AND start_time < ?
                  AND status IN ('PENDING', 'APPROVED', 'CHECKED_IN', 'COMPLETED')
                GROUP BY HOUR(start_time)
                ORDER BY booking_hour ASC
                """,
                (rs, rowNum) -> new PeakHourStatDto(
                        rs.getInt("booking_hour"),
                        rs.getLong("booking_count")
                ),
                Timestamp.valueOf(rangeStart),
                Timestamp.valueOf(rangeEnd)
        );
    }

    public List<RoomUtilizationDto> findLeastUsedRooms(LocalDateTime rangeStart, LocalDateTime rangeEnd, int limit) {
        Timestamp startTs = Timestamp.valueOf(rangeStart);
        Timestamp endTs = Timestamp.valueOf(rangeEnd);
        return jdbcTemplate.query(
                """
                SELECT
                    r.id AS room_id,
                    r.code AS room_code,
                    r.building AS building,
                    r.capacity AS capacity,
                    r.status AS status,
                    COALESCE(SUM(CASE WHEN b.id IS NOT NULL AND b.status IN ('PENDING', 'APPROVED', 'CHECKED_IN', 'COMPLETED') THEN 1 ELSE 0 END), 0) AS booking_count,
                    COALESCE(SUM(CASE WHEN b.id IS NOT NULL AND b.status IN ('CANCELLED', 'NO_SHOW') THEN 1 ELSE 0 END), 0) AS abandoned_count
                FROM rooms r
                LEFT JOIN bookings b ON b.room_id = r.id
                    AND b.start_time >= ? AND b.start_time < ?
                WHERE r.status = 'AVAILABLE'
                GROUP BY r.id, r.code, r.building, r.capacity, r.status
                ORDER BY booking_count ASC, r.code ASC
                LIMIT ?
                """,
                ROOM_UTILIZATION_MAPPER,
                startTs,
                endTs,
                limit
        );
    }

    public List<RoomUtilizationDto> findAbandonedRooms(LocalDateTime rangeStart, LocalDateTime rangeEnd, int limit) {
        Timestamp startTs = Timestamp.valueOf(rangeStart);
        Timestamp endTs = Timestamp.valueOf(rangeEnd);
        return jdbcTemplate.query(
                """
                SELECT
                    r.id AS room_id,
                    r.code AS room_code,
                    r.building AS building,
                    r.capacity AS capacity,
                    r.status AS status,
                    COUNT(b.id) AS booking_count,
                    SUM(CASE WHEN b.status IN ('CANCELLED', 'NO_SHOW') THEN 1 ELSE 0 END) AS abandoned_count
                FROM rooms r
                INNER JOIN bookings b ON b.room_id = r.id
                WHERE b.start_time >= ? AND b.start_time < ?
                GROUP BY r.id, r.code, r.building, r.capacity, r.status
                HAVING SUM(CASE WHEN b.status IN ('CANCELLED', 'NO_SHOW') THEN 1 ELSE 0 END) > 0
                ORDER BY abandoned_count DESC, booking_count DESC, r.code ASC
                LIMIT ?
                """,
                ROOM_UTILIZATION_MAPPER,
                startTs,
                endTs,
                limit
        );
    }

    private double calculateOccupancyRate(long occupiedMinutes, long availableRooms, int days) {
        if (availableRooms <= 0 || days <= 0 || occupiedMinutes <= 0) {
            return 0.0;
        }
        long capacityMinutes = availableRooms * (long) days * DAILY_OPERATING_MINUTES;
        double rawPercent = (occupiedMinutes * 100.0) / capacityMinutes;
        double rounded = Math.round(rawPercent * 10.0) / 10.0;
        return Math.min(100.0, rounded);
    }

    private record RoomCounts(long totalRooms, long availableRooms) {
    }

    private record BookingCounts(
            long totalBookings,
            long pendingBookings,
            long approvedBookings,
            long checkedInBookings,
            long completedBookings,
            long rejectedBookings,
            long cancelledBookings,
            long noShowBookings
    ) {
    }
}
