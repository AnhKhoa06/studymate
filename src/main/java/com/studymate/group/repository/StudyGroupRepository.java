package com.studymate.group.repository;

import com.studymate.group.entity.StudyGroup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudyGroupRepository extends JpaRepository<StudyGroup, Long> {

    /** Dung de kiem tra truong nhom nhanh, tranh load ca entity. */
    boolean existsByIdAndLeaderId(Long id, Long leaderId);

    /** Lay danh sach nhom ma nguoi dung la thanh vien (co phan trang). */
    @Query(
            value = "SELECT gm.group FROM GroupMember gm WHERE gm.userId = :userId ORDER BY gm.group.createdAt DESC",
            countQuery = "SELECT COUNT(gm) FROM GroupMember gm WHERE gm.userId = :userId"
    )
    Page<StudyGroup> findByMemberUserId(@Param("userId") Long userId, Pageable pageable);

    /** Kiem tra nhom con lich dat phong cho duyet hoac da duyet (tranh phu thuoc cheo module room). */
    @Query(
            value = "SELECT COUNT(*) FROM bookings WHERE group_id = :groupId AND status IN ('PENDING', 'APPROVED')",
            nativeQuery = true
    )
    long countActiveBookingsForGroup(@Param("groupId") Long groupId);
}
