package com.studymate.group.repository;

import com.studymate.group.entity.GroupMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GroupMemberRepository extends JpaRepository<GroupMember, Long> {

    /** Lay danh sach userId cua tat ca thanh vien nhom (bao gom truong nhom). */
    @Query("SELECT gm.userId FROM GroupMember gm WHERE gm.group.id = :groupId")
    List<Long> findUserIdsByGroupId(@Param("groupId") Long groupId);

    /** Kiem tra mot user co phai thanh vien nhom khong. */
    boolean existsByGroupIdAndUserId(Long groupId, Long userId);

    /** Dem so thanh vien hien tai cua nhom. */
    int countByGroupId(Long groupId);
}
