package com.studymate.room.repository;

import com.studymate.room.dto.RoomBlockDto;
import com.studymate.room.entity.RoomBlock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface RoomBlockRepository extends JpaRepository<RoomBlock, Long> {

    @Query("""
            SELECT b FROM RoomBlock b
            WHERE b.room.id = :roomId
              AND b.startTime < :endTime
              AND b.endTime > :startTime
            ORDER BY b.startTime ASC
            """)
    List<RoomBlock> findOverlapping(@Param("roomId") Long roomId,
                                    @Param("startTime") LocalDateTime startTime,
                                    @Param("endTime") LocalDateTime endTime);

    @Query("""
            SELECT b FROM RoomBlock b JOIN FETCH b.room
            WHERE b.room.id IN :roomIds
              AND b.startTime < :endTime
              AND b.endTime > :startTime
            """)
    List<RoomBlock> findOverlappingForRooms(@Param("roomIds") Collection<Long> roomIds,
                                            @Param("startTime") LocalDateTime startTime,
                                            @Param("endTime") LocalDateTime endTime);

    @Query(value = """
            SELECT new com.studymate.room.dto.RoomBlockDto(
                b.id, r.id, r.code, r.building, b.startTime, b.endTime, b.reason, b.createdAt
            )
            FROM RoomBlock b JOIN b.room r
            WHERE b.endTime > :now
            ORDER BY b.startTime ASC
            """,
            countQuery = "SELECT COUNT(b) FROM RoomBlock b WHERE b.endTime > :now")
    Page<RoomBlockDto> findUpcoming(@Param("now") LocalDateTime now, Pageable pageable);
}