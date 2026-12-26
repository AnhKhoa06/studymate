package com.studymate.room.repository;

import com.studymate.room.dto.RoomIssueReportDto;
import com.studymate.room.entity.IssueStatus;
import com.studymate.room.entity.RoomIssueReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RoomIssueReportRepository extends JpaRepository<RoomIssueReport, Long> {

    long countByStatus(IssueStatus status);

    @Query("""
            SELECT new com.studymate.room.dto.RoomIssueReportDto(
                ir.id, r.id, r.code, r.building, ir.bookingId,
                ir.reportedByUserId, u.fullName,
                ir.category, ir.description, ir.status,
                ir.resolvedByUserId, ir.resolvedAt, ir.createdAt
            )
            FROM RoomIssueReport ir
            JOIN ir.room r
            LEFT JOIN com.studymate.user.entity.User u ON u.id = ir.reportedByUserId
            WHERE (:status IS NULL OR ir.status = :status)
              AND (:roomId IS NULL OR r.id = :roomId)
            """)
    Page<RoomIssueReportDto> searchIssues(@Param("status") IssueStatus status,
                                          @Param("roomId") Long roomId,
                                          Pageable pageable);

    @Query("""
            SELECT new com.studymate.room.dto.RoomIssueReportDto(
                ir.id, r.id, r.code, r.building, ir.bookingId,
                ir.reportedByUserId, u.fullName,
                ir.category, ir.description, ir.status,
                ir.resolvedByUserId, ir.resolvedAt, ir.createdAt
            )
            FROM RoomIssueReport ir
            JOIN ir.room r
            LEFT JOIN com.studymate.user.entity.User u ON u.id = ir.reportedByUserId
            WHERE ir.id = :id
            """)
    Optional<RoomIssueReportDto> findDtoById(@Param("id") Long id);
}
