package com.studymate.group.service;

import com.studymate.group.dto.GroupCreateRequest;
import com.studymate.group.dto.GroupDetailDto;
import com.studymate.group.dto.GroupInvitationDto;
import com.studymate.group.dto.GroupSummaryDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

/**
 * Hop dong cua GroupService voi cac module khac va controller noi bo.
 * Khang va Lich chi goi qua interface nay, khong goi truc tiep implementation.
 */
public interface GroupService {

    // --- Cho Lich (gian tiep qua GroupLeaderCheckerImpl) ---

    boolean isGroupLeader(Long userId, Long groupId);

    // --- Cho Khang va Chat ---

    boolean isGroupMember(Long userId, Long groupId);

    List<Long> getMemberUserIds(Long groupId);

    Optional<GroupSummaryDto> findById(Long groupId);

    // --- Nghiep vu nhom (Buoc 3) ---

    GroupSummaryDto createGroup(Long leaderId, GroupCreateRequest request);

    Page<GroupSummaryDto> getMyGroups(Long userId, Pageable pageable);

    GroupDetailDto getGroupDetail(Long groupId, Long viewerUserId);

    void inviteMember(Long groupId, Long leaderId, String invitedEmail);

    void inviteMemberByUserId(Long groupId, Long leaderId, Long targetUserId);

    Page<GroupInvitationDto> getMyPendingInvitations(Long userId, Pageable pageable);

    void acceptInvitation(Long invitationId, Long userId);

    void declineInvitation(Long invitationId, Long userId);

    void removeMember(Long groupId, Long leaderId, Long targetUserId);

    void leaveGroup(Long groupId, Long userId);

    void deleteGroup(Long groupId, Long leaderId);

    void updateMaxMembers(Long groupId, Long leaderId, int maxMembers);

    class GroupNotFoundException extends RuntimeException {
        public GroupNotFoundException(String message) {
            super(message);
        }
    }

    class InvitationNotFoundException extends RuntimeException {
        public InvitationNotFoundException(String message) {
            super(message);
        }
    }

    class GroupRuleException extends RuntimeException {
        public GroupRuleException(String message) {
            super(message);
        }
    }
}
