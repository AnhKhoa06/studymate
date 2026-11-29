package com.studymate.group.repository;

import com.studymate.group.entity.GroupMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface GroupMemberRepository extends JpaRepository<GroupMember, Long> {

    /** Lay danh sach userId cua tat ca thanh vien nhom (bao gom truong nhom). */
    @Query("SELECT gm.userId FROM GroupMember gm WHERE gm.group.id = :groupId")
    List<Long> findUserIdsByGroupId(@Param("groupId") Long groupId);

    /** Lay danh sach thanh vien cua nhom theo thu tu tham gia. */
    List<GroupMember> findByGroupIdOrderByJoinedAtAsc(Long groupId);

    /** Kiem tra mot user co phai thanh vien nhom khong. */
    boolean existsByGroupIdAndUserId(Long groupId, Long userId);

    /** Dem so thanh vien hien tai cua nhom. */
    int countByGroupId(Long groupId);

    /** Dem so thanh vien theo lo de tranh N+1 khi hien thi danh sach nhom. */
    @Query("SELECT gm.group.id, COUNT(gm) FROM GroupMember gm WHERE gm.group.id IN :groupIds GROUP BY gm.group.id")
    List<Object[]> countByGroupIdIn(@Param("groupIds") Collection<Long> groupIds);

    /** Xoa mot thanh vien khoi nhom. */
    void deleteByGroupIdAndUserId(Long groupId, Long userId);
}
