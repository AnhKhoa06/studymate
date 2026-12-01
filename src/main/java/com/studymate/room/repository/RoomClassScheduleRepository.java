package com.studymate.room.repository;

import com.studymate.room.dto.RoomClassScheduleDto;
import com.studymate.room.entity.RoomClassSchedule;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface RoomClassScheduleRepository extends JpaRepository<RoomClassSchedule, Long> {

    @Query("""
            SELECT s FROM RoomClassSchedule s
            WHERE s.room.id = :roomId
              AND s.startDate <= :toDate
              AND s.endDate >= :fromDate
            """)
    List<RoomClassSchedule> findInRange(@Param("roomId") Long roomId,
                                        @Param("fromDate") LocalDate fromDate,
                                        @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT s FROM RoomClassSchedule s JOIN FETCH s.room
            WHERE s.room.id IN :roomIds
              AND s.startDate <= :toDate
              AND s.endDate >= :fromDate
            """)
    List<RoomClassSchedule> findForRoomsInRange(@Param("roomIds") Collection<Long> roomIds,
                                                @Param("fromDate") LocalDate fromDate,
                                                @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT s FROM RoomClassSchedule s JOIN FETCH s.room
            WHERE s.room.id IN :roomIds
              AND s.dayOfWeek = :dayOfWeek
              AND s.startDate <= :date
              AND s.endDate >= :date
            """)
    List<RoomClassSchedule> findForRoomsOnDate(@Param("roomIds") Collection<Long> roomIds,
                                               @Param("dayOfWeek") int dayOfWeek,
                                               @Param("date") LocalDate date);

    @Query(value = """
            SELECT new com.studymate.room.dto.RoomClassScheduleDto(
                s.id, r.id, r.code, r.building, s.dayOfWeek, s.startTime, s.endTime,
                s.subject, s.startDate, s.endDate
            )
            FROM RoomClassSchedule s JOIN s.room r
            WHERE (:keyword IS NULL
                   OR LOWER(r.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(r.building) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(s.subject) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY r.building ASC, r.code ASC, s.dayOfWeek ASC, s.startTime ASC
            """,
            countQuery = """
            SELECT COUNT(s)
            FROM RoomClassSchedule s JOIN s.room r
            WHERE (:keyword IS NULL
                   OR LOWER(r.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(r.building) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(s.subject) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<RoomClassScheduleDto> search(@Param("keyword") String keyword, Pageable pageable);
}