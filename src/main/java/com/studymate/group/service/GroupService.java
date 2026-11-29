package com.studymate.group.service;

import com.studymate.group.dto.GroupSummaryDto;

import java.util.List;
import java.util.Optional;

/**
 * Hop dong cua GroupService voi cac module khac.
 * Khang va Lich chi goi qua interface nay, khong goi truc tiep implementation.
 */
public interface GroupService {

    // --- Cho Lich (gian tiep qua GroupLeaderCheckerImpl) ---

    /**
     * Tra true neu userId la truong nhom (leader_id) cua groupId.
     * Dung boi GroupLeaderCheckerImpl de cap nhat bean cho module room.
     */
    boolean isGroupLeader(Long userId, Long groupId);

    // --- Cho Khang ---

    /**
     * Tra danh sach userId cua tat ca thanh vien nhom (bao gom ca truong nhom).
     * Tra danh sach rong neu nhom khong ton tai.
     */
    List<Long> getMemberUserIds(Long groupId);

    /**
     * Tra thong tin tom tat nhom.
     * Tra Optional.empty() neu nhom khong ton tai.
     */
    Optional<GroupSummaryDto> findById(Long groupId);
}
