package com.studymate.room.repository;

import com.studymate.room.dto.ReputationLogDto;
import com.studymate.room.entity.ReputationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReputationLogRepository extends JpaRepository<ReputationLog, Long> {

    @Query("""
            SELECT new com.studymate.room.dto.ReputationLogDto(
                l.id, l.bookingId, l.delta, l.scoreAfter, l.reason, l.createdAt
            )
            FROM ReputationLog l
            WHERE l.userId = :userId
            ORDER BY l.createdAt DESC, l.id DESC
            """)
    List<ReputationLogDto> findRecentByUserId(@Param("userId") Long userId);
}
