package com.studymate.group.service;

import com.studymate.common.event.InvitationAcceptedEvent;
import com.studymate.common.event.InvitationDeclinedEvent;
import com.studymate.common.event.InvitationSentEvent;
import com.studymate.common.event.MemberLeftEvent;
import com.studymate.common.event.MemberRemovedEvent;
import com.studymate.group.dto.GroupCreateRequest;
import com.studymate.group.dto.GroupDetailDto;
import com.studymate.group.dto.GroupInvitationDto;
import com.studymate.group.dto.GroupMemberDto;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.entity.GroupInvitation;
import com.studymate.group.entity.GroupMember;
import com.studymate.group.entity.InvitationStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupInvitationRepository;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.service.ProfileService;
import com.studymate.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class GroupServiceImpl implements GroupService {

    private final StudyGroupRepository studyGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final GroupInvitationRepository groupInvitationRepository;
    private final UserService userService;
    private final ProfileService profileService;
    private final ApplicationEventPublisher eventPublisher;

    public GroupServiceImpl(StudyGroupRepository studyGroupRepository,
                            GroupMemberRepository groupMemberRepository,
                            GroupInvitationRepository groupInvitationRepository,
                            UserService userService,
                            ProfileService profileService,
                            ApplicationEventPublisher eventPublisher) {
        this.studyGroupRepository = studyGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.groupInvitationRepository = groupInvitationRepository;
        this.userService = userService;
        this.profileService = profileService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public boolean isGroupLeader(Long userId, Long groupId) {
        if (userId == null || groupId == null) {
            return false;
        }
        return studyGroupRepository.existsByIdAndLeaderId(groupId, userId);
    }

    @Override
    public boolean isGroupMember(Long userId, Long groupId) {
        if (userId == null || groupId == null) {
            return false;
        }
        return groupMemberRepository.existsByGroupIdAndUserId(groupId, userId);
    }

    @Override
    public List<Long> getMemberUserIds(Long groupId) {
        return groupMemberRepository.findUserIdsByGroupId(groupId);
    }

    @Override
    public Optional<GroupSummaryDto> findById(Long groupId) {
        return studyGroupRepository.findById(groupId)
                .map(group -> toSummaryDto(group, groupMemberRepository.countByGroupId(group.getId())));
    }

    @Override
    @Transactional
    public GroupSummaryDto createGroup(Long leaderId, GroupCreateRequest request) {
        LocalDateTime now = LocalDateTime.now();

        StudyGroup group = new StudyGroup();
        group.setName(request.getName().trim());
        group.setSubjectCode(request.getSubjectCode().trim().toUpperCase());
        group.setSubjectName(request.getSubjectName().trim());
        group.setMaxMembers(request.getMaxMembers());
        group.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        group.setLeaderId(leaderId);
        group.setCreatedAt(now);
        group.setUpdatedAt(now);

        StudyGroup saved = studyGroupRepository.save(group);

        // Truong nhom cung la thanh vien dau tien trong group_members
        GroupMember leaderMember = new GroupMember();
        leaderMember.setGroup(saved);
        leaderMember.setUserId(leaderId);
        leaderMember.setJoinedAt(now);
        groupMemberRepository.save(leaderMember);

        return toSummaryDto(saved, 1);
    }

    @Override
    public Page<GroupSummaryDto> getMyGroups(Long userId, Pageable pageable) {
        Page<StudyGroup> page = studyGroupRepository.findByMemberUserId(userId, pageable);
        if (page.isEmpty()) {
            return page.map(g -> toSummaryDto(g, 0));
        }

        // Dem thanh vien theo lo de tranh N+1 query
        List<Long> groupIds = page.getContent().stream().map(StudyGroup::getId).toList();
        Map<Long, Integer> counts = new HashMap<>();
        for (Object[] row : groupMemberRepository.countByGroupIdIn(groupIds)) {
            counts.put((Long) row[0], ((Number) row[1]).intValue());
        }

        return page.map(g -> toSummaryDto(g, counts.getOrDefault(g.getId(), 0)));
    }

    @Override
    public GroupDetailDto getGroupDetail(Long groupId, Long viewerUserId) {
        StudyGroup group = requireGroup(groupId);
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, viewerUserId)) {
            throw new AccessDeniedException("Bạn không phải thành viên của nhóm này");
        }

        boolean viewerIsLeader = group.getLeaderId().equals(viewerUserId);
        List<GroupMember> members = groupMemberRepository.findByGroupIdOrderByJoinedAtAsc(groupId);
        List<GroupInvitation> pendingInvitations = viewerIsLeader
                ? groupInvitationRepository.findByGroupIdAndStatusOrderByCreatedAtDesc(groupId, InvitationStatus.PENDING)
                : List.of();

        // Gom tat ca userId de tai thong tin ho so mot lan
        Set<Long> userIds = new LinkedHashSet<>();
        members.forEach(m -> userIds.add(m.getUserId()));
        pendingInvitations.forEach(inv -> {
            userIds.add(inv.getInvitedUserId());
            userIds.add(inv.getInvitedById());
        });
        Map<Long, ProfileViewDto> profileMap = loadProfiles(userIds);

        List<GroupMemberDto> memberDtos = members.stream()
                .map(m -> {
                    ProfileViewDto p = profileMap.get(m.getUserId());
                    return new GroupMemberDto(
                            m.getUserId(),
                            p != null ? p.fullName() : "Sinh viên #" + m.getUserId(),
                            p != null ? p.email() : "",
                            group.getLeaderId().equals(m.getUserId()),
                            m.getJoinedAt()
                    );
                })
                .toList();

        List<GroupInvitationDto> invitationDtos = pendingInvitations.stream()
                .map(inv -> toInvitationDto(inv, profileMap))
                .toList();

        return new GroupDetailDto(
                group.getId(),
                group.getName(),
                group.getSubjectCode(),
                group.getSubjectName(),
                group.getMaxMembers(),
                members.size(),
                group.getDescription(),
                group.getLeaderId(),
                viewerIsLeader,
                group.getCreatedAt(),
                memberDtos,
                invitationDtos
        );
    }

    @Override
    @Transactional
    public void inviteMember(Long groupId, Long leaderId, String invitedEmail) {
        StudyGroup group = requireGroup(groupId);
        requireLeader(group, leaderId);

        User targetUser = userService.findByEmail(invitedEmail)
                .filter(u -> u.isEnabled() && u.getRole() == Role.STUDENT)
                .orElseThrow(() -> new GroupRuleException("Không tìm thấy sinh viên hoạt động với email này"));

        inviteTargetUser(group, leaderId, targetUser);
    }

    @Override
    @Transactional
    public void inviteMemberByUserId(Long groupId, Long leaderId, Long targetUserId) {
        StudyGroup group = requireGroup(groupId);
        requireLeader(group, leaderId);

        User targetUser = userService.findById(targetUserId)
                .filter(u -> u.isEnabled() && u.getRole() == Role.STUDENT)
                .orElseThrow(() -> new GroupRuleException("Không tìm thấy sinh viên hoạt động để mời"));

        inviteTargetUser(group, leaderId, targetUser);
    }

    private void inviteTargetUser(StudyGroup group, Long leaderId, User targetUser) {
        Long groupId = group.getId();
        if (targetUser.getId().equals(leaderId)) {
            throw new GroupRuleException("Bạn không thể tự mời chính mình");
        }
        if (groupMemberRepository.existsByGroupIdAndUserId(groupId, targetUser.getId())) {
            throw new GroupRuleException("Sinh viên này đã là thành viên của nhóm");
        }

        Optional<GroupInvitation> existingOpt = groupInvitationRepository
                .findByGroupIdAndInvitedUserId(groupId, targetUser.getId());
        if (existingOpt.isPresent() && existingOpt.get().getStatus() == InvitationStatus.PENDING) {
            throw new GroupRuleException("Đã tồn tại lời mời cho sinh viên này trong nhóm");
        }

        int currentCount = groupMemberRepository.countByGroupId(groupId);
        if (currentCount >= group.getMaxMembers()) {
            throw new GroupRuleException("Nhóm đã đạt sức chứa tối đa (" + group.getMaxMembers() + " thành viên)");
        }

        // Tái sử dụng bản ghi cũ (ACCEPTED/DECLINED) để không vi phạm UNIQUE(group_id, invited_user_id)
        GroupInvitation invitation = existingOpt.orElseGet(GroupInvitation::new);
        invitation.setGroup(group);
        invitation.setInvitedUserId(targetUser.getId());
        invitation.setInvitedById(leaderId);
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setCreatedAt(LocalDateTime.now());
        invitation.setRespondedAt(null);
        groupInvitationRepository.save(invitation);

        eventPublisher.publishEvent(new InvitationSentEvent(
                group.getId(),
                group.getName(),
                targetUser.getId(),
                leaderId
        ));
    }

    @Override
    public Page<GroupInvitationDto> getMyPendingInvitations(Long userId, Pageable pageable) {
        Page<GroupInvitation> page = groupInvitationRepository
                .findByInvitedUserIdAndStatusOrderByCreatedAtDesc(userId, InvitationStatus.PENDING, pageable);
        if (page.isEmpty()) {
            return page.map(inv -> toInvitationDto(inv, Map.of()));
        }

        Set<Long> userIds = new LinkedHashSet<>();
        page.getContent().forEach(inv -> {
            userIds.add(inv.getInvitedUserId());
            userIds.add(inv.getInvitedById());
        });
        Map<Long, ProfileViewDto> profileMap = loadProfiles(userIds);

        return page.map(inv -> toInvitationDto(inv, profileMap));
    }

    @Override
    @Transactional
    public void acceptInvitation(Long invitationId, Long userId) {
        GroupInvitation invitation = groupInvitationRepository.findWithGroupById(invitationId)
                .orElseThrow(() -> new InvitationNotFoundException("Không tìm thấy lời mời"));

        if (!invitation.getInvitedUserId().equals(userId)) {
            throw new AccessDeniedException("Bạn không có quyền phản hồi lời mời này");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new GroupRuleException("Lời mời này đã được phản hồi trước đó");
        }

        StudyGroup group = invitation.getGroup();
        if (groupMemberRepository.existsByGroupIdAndUserId(group.getId(), userId)) {
            throw new GroupRuleException("Bạn đã là thành viên của nhóm này");
        }

        int currentCount = groupMemberRepository.countByGroupId(group.getId());
        if (currentCount >= group.getMaxMembers()) {
            throw new GroupRuleException("Nhóm đã đủ thành viên tối đa, không thể tham gia thêm");
        }

        LocalDateTime now = LocalDateTime.now();
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setRespondedAt(now);
        groupInvitationRepository.save(invitation);

        GroupMember member = new GroupMember();
        member.setGroup(group);
        member.setUserId(userId);
        member.setJoinedAt(now);
        groupMemberRepository.save(member);

        ProfileViewDto profile = profileService.getProfileForUser(userId);
        eventPublisher.publishEvent(new InvitationAcceptedEvent(
                group.getId(),
                group.getName(),
                userId,
                profile.fullName()
        ));
    }

    @Override
    @Transactional
    public void declineInvitation(Long invitationId, Long userId) {
        GroupInvitation invitation = groupInvitationRepository.findWithGroupById(invitationId)
                .orElseThrow(() -> new InvitationNotFoundException("Không tìm thấy lời mời"));

        if (!invitation.getInvitedUserId().equals(userId)) {
            throw new AccessDeniedException("Bạn không có quyền phản hồi lời mời này");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new GroupRuleException("Lời mời này đã được phản hồi trước đó");
        }

        invitation.setStatus(InvitationStatus.DECLINED);
        invitation.setRespondedAt(LocalDateTime.now());
        groupInvitationRepository.save(invitation);

        StudyGroup group = invitation.getGroup();
        eventPublisher.publishEvent(new InvitationDeclinedEvent(
                group.getId(),
                group.getName(),
                userId
        ));
    }

    @Override
    @Transactional
    public void removeMember(Long groupId, Long leaderId, Long targetUserId) {
        StudyGroup group = requireGroup(groupId);
        requireLeader(group, leaderId);

        if (leaderId.equals(targetUserId)) {
            throw new GroupRuleException("Trưởng nhóm không thể tự xóa chính mình");
        }
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, targetUserId)) {
            throw new GroupRuleException("Người dùng không phải là thành viên của nhóm");
        }

        groupMemberRepository.deleteByGroupIdAndUserId(groupId, targetUserId);

        eventPublisher.publishEvent(new MemberRemovedEvent(
                group.getId(),
                group.getName(),
                targetUserId,
                leaderId
        ));
    }

    @Override
    @Transactional
    public void leaveGroup(Long groupId, Long userId) {
        StudyGroup group = requireGroup(groupId);

        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, userId)) {
            throw new AccessDeniedException("Bạn không phải thành viên của nhóm này");
        }
        if (group.getLeaderId().equals(userId)) {
            throw new GroupRuleException("Trưởng nhóm không thể rời nhóm");
        }

        groupMemberRepository.deleteByGroupIdAndUserId(groupId, userId);

        eventPublisher.publishEvent(new MemberLeftEvent(
                group.getId(),
                group.getName(),
                userId
        ));
    }

    @Override
    @Transactional
    public void deleteGroup(Long groupId, Long leaderId) {
        StudyGroup group = requireGroup(groupId);
        requireLeader(group, leaderId);

        if (studyGroupRepository.countActiveBookingsForGroup(groupId) > 0) {
            throw new GroupRuleException(
                    "Nhóm đang có lịch đặt phòng chờ duyệt hoặc đã duyệt. Vui lòng hủy hoặc trả phòng trước khi xóa nhóm.");
        }

        studyGroupRepository.delete(group);
    }

    @Override
    @Transactional
    public void updateMaxMembers(Long groupId, Long leaderId, int maxMembers) {
        StudyGroup group = requireGroup(groupId);
        requireLeader(group, leaderId);

        if (maxMembers < 2 || maxMembers > 50) {
            throw new GroupRuleException("Số lượng thành viên tối đa phải từ 2 đến 50");
        }
        int currentCount = groupMemberRepository.countByGroupId(groupId);
        if (maxMembers < currentCount) {
            throw new GroupRuleException(
                    "Số lượng tối đa không thể nhỏ hơn số thành viên hiện tại (" + currentCount + ")");
        }

        group.setMaxMembers(maxMembers);
        group.setUpdatedAt(LocalDateTime.now());
        studyGroupRepository.save(group);
    }

    // --- Phuong thuc noi bo ---

    private StudyGroup requireGroup(Long groupId) {
        return studyGroupRepository.findById(groupId)
                .orElseThrow(() -> new GroupNotFoundException("Không tìm thấy nhóm học"));
    }

    private void requireLeader(StudyGroup group, Long userId) {
        if (!group.getLeaderId().equals(userId)) {
            throw new AccessDeniedException("Chỉ trưởng nhóm mới có quyền thực hiện thao tác này");
        }
    }

    private GroupSummaryDto toSummaryDto(StudyGroup group, int memberCount) {
        return new GroupSummaryDto(
                group.getId(),
                group.getName(),
                group.getSubjectCode(),
                group.getSubjectName(),
                group.getMaxMembers(),
                memberCount,
                group.getLeaderId()
        );
    }

    private GroupInvitationDto toInvitationDto(GroupInvitation inv, Map<Long, ProfileViewDto> profileMap) {
        StudyGroup group = inv.getGroup();
        ProfileViewDto invitedProfile = profileMap.get(inv.getInvitedUserId());
        ProfileViewDto inviterProfile = profileMap.get(inv.getInvitedById());
        return new GroupInvitationDto(
                inv.getId(),
                group.getId(),
                group.getName(),
                group.getSubjectCode(),
                group.getSubjectName(),
                inv.getInvitedUserId(),
                invitedProfile != null ? invitedProfile.fullName() : "Sinh viên #" + inv.getInvitedUserId(),
                invitedProfile != null ? invitedProfile.email() : "",
                inv.getInvitedById(),
                inviterProfile != null ? inviterProfile.fullName() : "Sinh viên #" + inv.getInvitedById(),
                inv.getStatus(),
                inv.getCreatedAt()
        );
    }

    private Map<Long, ProfileViewDto> loadProfiles(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ProfileViewDto> result = new HashMap<>();
        for (ProfileViewDto dto : profileService.getProfilesByUserIds(userIds)) {
            result.put(dto.userId(), dto);
        }
        // User moi dang ky co the chua co StudentProfile, tai tung user con thieu qua getProfileForUser
        for (Long uid : userIds) {
            if (!result.containsKey(uid)) {
                try {
                    result.put(uid, profileService.getProfileForUser(uid));
                } catch (IllegalArgumentException ignored) {
                    // Bo qua neu user khong ton tai
                }
            }
        }
        return result;
    }
}
