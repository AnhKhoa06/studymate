package com.studymate.room.repository;

import com.studymate.room.dto.BookingDto;
import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    long countByStatus(BookingStatus status);

    boolean existsByRoomId(Long roomId);

    boolean existsByRoomIdAndStatusIn(Long roomId, Collection<BookingStatus> statuses);

    long countByGroupIdAndStatusIn(Long groupId, Collection<BookingStatus> statuses);

    @Modifying
    @Query("DELETE FROM Booking b WHERE b.room.id = :roomId")
    void deleteAllByRoomId(@Param("roomId") Long roomId);

    // Kiem tra chong lan khung gio [startTime, endTime) voi cac trang thai dang giu phong
    @Query("""
            SELECT COUNT(b) > 0
            FROM Booking b
            WHERE b.room.id = :roomId
              AND b.status IN :activeStatuses
              AND b.startTime < :endTime
              AND b.endTime > :startTime
            """)
    boolean existsOverlappingBooking(@Param("roomId") Long roomId,
                                     @Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime,
                                     @Param("activeStatuses") Collection<BookingStatus> activeStatuses);

    // Chong om phong: cung 1 nhom khong duoc dat 2 phong trung khung gio
    @Query("""
            SELECT COUNT(b) > 0
            FROM Booking b
            WHERE b.groupId = :groupId
              AND b.status IN :activeStatuses
              AND b.startTime < :endTime
              AND b.endTime > :startTime
            """)
    boolean existsOverlappingBookingForGroup(@Param("groupId") Long groupId,
                                             @Param("startTime") LocalDateTime startTime,
                                             @Param("endTime") LocalDateTime endTime,
                                             @Param("activeStatuses") Collection<BookingStatus> activeStatuses);

    @Query("""
            SELECT b.id
            FROM Booking b
            WHERE b.status = com.studymate.room.entity.BookingStatus.APPROVED
              AND b.startTime < :cutoff
            """)
    List<Long> findOverdueApprovedBookingIds(@Param("cutoff") LocalDateTime cutoff);

    @Query("""
            SELECT b
            FROM Booking b
            JOIN FETCH b.room
            WHERE b.id = :id
            """)
    Optional<Booking> findByIdWithRoom(@Param("id") Long id);

    // Khoa dong booking trong transaction check-in va auto NO_SHOW de tranh race condition
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b
            FROM Booking b
            JOIN FETCH b.room
            WHERE b.id = :id
            """)
    Optional<Booking> findByIdForUpdateWithRoom(@Param("id") Long id);

    @Query("""
            SELECT new com.studymate.room.dto.BookingDto(
                b.id, r.id, r.code, r.building,
                b.groupId, g.name,
                b.requestedByUserId, u.fullName,
                COALESCE(rep.score, 100),
                b.startTime, b.endTime, b.purpose, b.status, b.rejectionReason,
                b.reviewedByUserId, b.reviewedAt,
                b.checkInCode, b.checkedInAt, b.checkedInByUserId,
                b.createdAt
            )
            FROM Booking b
            JOIN b.room r
            LEFT JOIN com.studymate.group.entity.StudyGroup g ON g.id = b.groupId
            LEFT JOIN com.studymate.user.entity.User u ON u.id = b.requestedByUserId
            LEFT JOIN com.studymate.room.entity.BookingReputation rep ON rep.userId = b.requestedByUserId
            WHERE r.id = :roomId
              AND b.status IN :statuses
              AND b.startTime < :rangeEnd
              AND b.endTime > :rangeStart
            ORDER BY b.startTime ASC
            """)
    List<BookingDto> findRoomBookingsInRange(@Param("roomId") Long roomId,
                                             @Param("rangeStart") LocalDateTime rangeStart,
                                             @Param("rangeEnd") LocalDateTime rangeEnd,
                                             @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
            SELECT new com.studymate.room.dto.BookingDto(
                b.id, r.id, r.code, r.building,
                b.groupId, g.name,
                b.requestedByUserId, u.fullName,
                COALESCE(rep.score, 100),
                b.startTime, b.endTime, b.purpose, b.status, b.rejectionReason,
                b.reviewedByUserId, b.reviewedAt,
                b.checkInCode, b.checkedInAt, b.checkedInByUserId,
                b.createdAt
            )
            FROM Booking b
            JOIN b.room r
            LEFT JOIN com.studymate.group.entity.StudyGroup g ON g.id = b.groupId
            LEFT JOIN com.studymate.user.entity.User u ON u.id = b.requestedByUserId
            LEFT JOIN com.studymate.room.entity.BookingReputation rep ON rep.userId = b.requestedByUserId
            WHERE r.id IN :roomIds
              AND b.status IN :statuses
              AND b.startTime < :rangeEnd
              AND b.endTime > :rangeStart
            ORDER BY b.startTime ASC
            """)
    List<BookingDto> findBookingsForRoomsInRange(@Param("roomIds") Collection<Long> roomIds,
                                                 @Param("rangeStart") LocalDateTime rangeStart,
                                                 @Param("rangeEnd") LocalDateTime rangeEnd,
                                                 @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
            SELECT new com.studymate.room.dto.BookingDto(
                b.id, r.id, r.code, r.building,
                b.groupId, g.name,
                b.requestedByUserId, u.fullName,
                COALESCE(rep.score, 100),
                b.startTime, b.endTime, b.purpose, b.status, b.rejectionReason,
                b.reviewedByUserId, b.reviewedAt,
                b.checkInCode, b.checkedInAt, b.checkedInByUserId,
                b.createdAt
            )
            FROM Booking b
            JOIN b.room r
            LEFT JOIN com.studymate.group.entity.StudyGroup g ON g.id = b.groupId
            LEFT JOIN com.studymate.user.entity.User u ON u.id = b.requestedByUserId
            LEFT JOIN com.studymate.room.entity.BookingReputation rep ON rep.userId = b.requestedByUserId
            WHERE b.requestedByUserId = :userId
              AND (:status IS NULL OR b.status = :status)
            """)
    Page<BookingDto> findByRequestedByUserIdAndStatus(@Param("userId") Long userId,
                                                      @Param("status") BookingStatus status,
                                                      Pageable pageable);

    @Query("""
            SELECT new com.studymate.room.dto.BookingDto(
                b.id, r.id, r.code, r.building,
                b.groupId, g.name,
                b.requestedByUserId, u.fullName,
                COALESCE(rep.score, 100),
                b.startTime, b.endTime, b.purpose, b.status, b.rejectionReason,
                b.reviewedByUserId, b.reviewedAt,
                b.checkInCode, b.checkedInAt, b.checkedInByUserId,
                b.createdAt
            )
            FROM Booking b
            JOIN b.room r
            LEFT JOIN com.studymate.group.entity.StudyGroup g ON g.id = b.groupId
            LEFT JOIN com.studymate.user.entity.User u ON u.id = b.requestedByUserId
            LEFT JOIN com.studymate.room.entity.BookingReputation rep ON rep.userId = b.requestedByUserId
            WHERE (b.requestedByUserId = :userId OR (:hasGroups = true AND b.groupId IN :groupIds))
              AND (:status IS NULL OR b.status = :status)
            """)
    Page<BookingDto> findStudentOrGroupBookings(@Param("userId") Long userId,
                                                @Param("hasGroups") boolean hasGroups,
                                                @Param("groupIds") Collection<Long> groupIds,
                                                @Param("status") BookingStatus status,
                                                Pageable pageable);

    @Query("""
            SELECT new com.studymate.room.dto.BookingDto(
                b.id, r.id, r.code, r.building,
                b.groupId, g.name,
                b.requestedByUserId, u.fullName,
                COALESCE(rep.score, 100),
                b.startTime, b.endTime, b.purpose, b.status, b.rejectionReason,
                b.reviewedByUserId, b.reviewedAt,
                b.checkInCode, b.checkedInAt, b.checkedInByUserId,
                b.createdAt
            )
            FROM Booking b
            JOIN b.room r
            LEFT JOIN com.studymate.group.entity.StudyGroup g ON g.id = b.groupId
            LEFT JOIN com.studymate.user.entity.User u ON u.id = b.requestedByUserId
            LEFT JOIN com.studymate.room.entity.BookingReputation rep ON rep.userId = b.requestedByUserId
            WHERE (:status IS NULL OR b.status = :status)
              AND (:keyword IS NULL
                   OR LOWER(r.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(r.building) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(b.purpose) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<BookingDto> searchBookings(@Param("status") BookingStatus status,
                                    @Param("keyword") String keyword,
                                    Pageable pageable);

    @Query("""
            SELECT new com.studymate.room.dto.BookingDto(
                b.id, r.id, r.code, r.building,
                b.groupId, g.name,
                b.requestedByUserId, u.fullName,
                COALESCE(rep.score, 100),
                b.startTime, b.endTime, b.purpose, b.status, b.rejectionReason,
                b.reviewedByUserId, b.reviewedAt,
                b.checkInCode, b.checkedInAt, b.checkedInByUserId,
                b.createdAt
            )
            FROM Booking b
            JOIN b.room r
            LEFT JOIN com.studymate.group.entity.StudyGroup g ON g.id = b.groupId
            LEFT JOIN com.studymate.user.entity.User u ON u.id = b.requestedByUserId
            LEFT JOIN com.studymate.room.entity.BookingReputation rep ON rep.userId = b.requestedByUserId
            WHERE b.requestedByUserId = :userId
            """)
    Page<BookingDto> findByRequestedByUserId(@Param("userId") Long userId, Pageable pageable);
}
