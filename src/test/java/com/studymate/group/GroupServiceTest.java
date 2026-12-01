package com.studymate.group;

import com.studymate.common.event.InvitationAcceptedEvent;
import com.studymate.common.event.InvitationSentEvent;
import com.studymate.common.event.MemberLeftEvent;
import com.studymate.common.event.MemberRemovedEvent;
import com.studymate.group.dto.GroupCreateRequest;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.entity.GroupInvitation;
import com.studymate.group.entity.GroupMember;
import com.studymate.group.entity.InvitationStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupInvitationRepository;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.group.service.GroupService;
import com.studymate.group.service.GroupServiceImpl;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.service.ProfileService;
import com.studymate.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupServiceTest {

    @Mock
    private StudyGroupRepository studyGroupRepository;

    @Mock
    private GroupMemberRepository groupMemberRepository;

    @Mock
    private GroupInvitationRepository groupInvitationRepository;

    @Mock
    private UserService userService;

    @Mock
    private ProfileService profileService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private GroupServiceImpl groupService;

    private StudyGroup sampleGroup;
    private User targetStudent;

    @BeforeEach
    void setUp() {
        sampleGroup = new StudyGroup();
        sampleGroup.setId(1L);
        sampleGroup.setName("Nhom OOP");
        sampleGroup.setSubjectCode("INT2204");
        sampleGroup.setSubjectName("Phat trien phan mem huong doi tuong");
        sampleGroup.setMaxMembers(3);
        sampleGroup.setLeaderId(10L);
        sampleGroup.setCreatedAt(LocalDateTime.now());
        sampleGroup.setUpdatedAt(LocalDateTime.now());

        targetStudent = new User();
        targetStudent.setId(20L);
        targetStudent.setEmail("member@studymate.test");
        targetStudent.setFullName("Nguyen Van B");
        targetStudent.setRole(Role.STUDENT);
        targetStudent.setEnabled(true);
    }

    @Test
    @DisplayName("isGroupLeader — dung truong nhom tra true, nguoi khac tra false")
    void isGroupLeader_correctResults() {
        when(studyGroupRepository.existsByIdAndLeaderId(1L, 10L)).thenReturn(true);
        when(studyGroupRepository.existsByIdAndLeaderId(1L, 99L)).thenReturn(false);

        assertThat(groupService.isGroupLeader(10L, 1L)).isTrue();
        assertThat(groupService.isGroupLeader(99L, 1L)).isFalse();
    }

    @Test
    @DisplayName("getMemberUserIds — tra danh sach tu repository")
    void getMemberUserIds_delegatesToRepository() {
        when(groupMemberRepository.findUserIdsByGroupId(1L)).thenReturn(List.of(10L, 11L, 12L));

        List<Long> ids = groupService.getMemberUserIds(1L);

        assertThat(ids).containsExactlyInAnyOrder(10L, 11L, 12L);
    }

    @Test
    @DisplayName("findById — nhom ton tai tra GroupSummaryDto dung truong")
    void findById_existingGroup_returnsSummary() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(groupMemberRepository.countByGroupId(1L)).thenReturn(2);

        Optional<GroupSummaryDto> result = groupService.findById(1L);

        assertThat(result).isPresent();
        GroupSummaryDto dto = result.get();
        assertThat(dto.id()).isEqualTo(1L);
        assertThat(dto.name()).isEqualTo("Nhom OOP");
        assertThat(dto.maxMembers()).isEqualTo(3);
        assertThat(dto.currentMemberCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("createGroup — luu nhom va tu dong them truong nhom vao group_members")
    void createGroup_savesGroupAndLeaderMember() {
        GroupCreateRequest req = new GroupCreateRequest("Nhom Java", "INT2204", "OOP", 5, "Mo ta");
        when(studyGroupRepository.save(any(StudyGroup.class))).thenAnswer(inv -> {
            StudyGroup g = inv.getArgument(0);
            g.setId(99L);
            return g;
        });

        GroupSummaryDto dto = groupService.createGroup(10L, req);

        assertThat(dto.id()).isEqualTo(99L);
        assertThat(dto.leaderId()).isEqualTo(10L);
        assertThat(dto.currentMemberCount()).isEqualTo(1);
        verify(groupMemberRepository).save(any(GroupMember.class));
    }

    @Test
    @DisplayName("inviteMember — chi truong nhom duoc moi, khong phai truong nhom bi AccessDeniedException")
    void inviteMember_nonLeader_throwsAccessDenied() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));

        assertThatThrownBy(() -> groupService.inviteMember(1L, 99L, "member@studymate.test"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("inviteMember — tu choi loi moi trung")
    void inviteMember_duplicateInvitation_throwsGroupRuleException() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(userService.findByEmail("member@studymate.test")).thenReturn(Optional.of(targetStudent));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(false);
        GroupInvitation pending = new GroupInvitation();
        pending.setStatus(InvitationStatus.PENDING);
        when(groupInvitationRepository.findByGroupIdAndInvitedUserId(1L, 20L)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> groupService.inviteMember(1L, 10L, "member@studymate.test"))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("Đã tồn tại lời mời");
    }

    @Test
    @DisplayName("inviteMember — tu choi khi nhom da du suc chua")
    void inviteMember_groupFull_throwsGroupRuleException() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(userService.findByEmail("member@studymate.test")).thenReturn(Optional.of(targetStudent));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(false);
        when(groupInvitationRepository.findByGroupIdAndInvitedUserId(1L, 20L)).thenReturn(Optional.empty());
        when(groupMemberRepository.countByGroupId(1L)).thenReturn(3);

        assertThatThrownBy(() -> groupService.inviteMember(1L, 10L, "member@studymate.test"))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("sức chứa tối đa");
    }

    @Test
    @DisplayName("inviteMember — thanh cong luu loi moi va phat InvitationSentEvent")
    void inviteMember_success_savesAndPublishesEvent() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(userService.findByEmail("member@studymate.test")).thenReturn(Optional.of(targetStudent));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(false);
        when(groupInvitationRepository.findByGroupIdAndInvitedUserId(1L, 20L)).thenReturn(Optional.empty());
        when(groupMemberRepository.countByGroupId(1L)).thenReturn(1);

        groupService.inviteMember(1L, 10L, "member@studymate.test");

        verify(groupInvitationRepository).save(any(GroupInvitation.class));
        verify(eventPublisher).publishEvent(new InvitationSentEvent(1L, "Nhom OOP", 20L, 10L));
    }

    @Test
    @DisplayName("acceptInvitation — nguoi khac khong chap nhan duoc loi moi (AccessDeniedException)")
    void acceptInvitation_wrongUser_throwsAccessDenied() {
        GroupInvitation inv = new GroupInvitation();
        inv.setId(5L);
        inv.setGroup(sampleGroup);
        inv.setInvitedUserId(20L);
        inv.setStatus(InvitationStatus.PENDING);

        when(groupInvitationRepository.findWithGroupById(5L)).thenReturn(Optional.of(inv));

        assertThatThrownBy(() -> groupService.acceptInvitation(5L, 99L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("acceptInvitation — nhom day luc chap nhan bi tu choi")
    void acceptInvitation_groupFull_throwsGroupRuleException() {
        GroupInvitation inv = new GroupInvitation();
        inv.setId(5L);
        inv.setGroup(sampleGroup);
        inv.setInvitedUserId(20L);
        inv.setStatus(InvitationStatus.PENDING);

        when(groupInvitationRepository.findWithGroupById(5L)).thenReturn(Optional.of(inv));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(false);
        when(groupMemberRepository.countByGroupId(1L)).thenReturn(3);

        assertThatThrownBy(() -> groupService.acceptInvitation(5L, 20L))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("đủ thành viên");
    }

    @Test
    @DisplayName("acceptInvitation — thanh cong them thanh vien va phat InvitationAcceptedEvent")
    void acceptInvitation_success() {
        GroupInvitation inv = new GroupInvitation();
        inv.setId(5L);
        inv.setGroup(sampleGroup);
        inv.setInvitedUserId(20L);
        inv.setStatus(InvitationStatus.PENDING);

        when(groupInvitationRepository.findWithGroupById(5L)).thenReturn(Optional.of(inv));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(false);
        when(groupMemberRepository.countByGroupId(1L)).thenReturn(1);
        when(profileService.getProfileForUser(20L)).thenReturn(
                new ProfileViewDto(20L, "Nguyen Van B", "member@studymate.test", Role.STUDENT,
                        null, null, null, null, null, List.of(), List.of(), null)
        );

        groupService.acceptInvitation(5L, 20L);

        assertThat(inv.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        verify(groupMemberRepository).save(any(GroupMember.class));
        verify(eventPublisher).publishEvent(new InvitationAcceptedEvent(1L, "Nhom OOP", 20L, "Nguyen Van B"));
    }

    @Test
    @DisplayName("removeMember — chi truong nhom moi duoc xoa thanh vien")
    void removeMember_nonLeader_throwsAccessDenied() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));

        assertThatThrownBy(() -> groupService.removeMember(1L, 20L, 21L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("removeMember — truong nhom xoa thanh vien thanh cong va phat MemberRemovedEvent")
    void removeMember_leaderSuccess() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(true);

        groupService.removeMember(1L, 10L, 20L);

        verify(groupMemberRepository).deleteByGroupIdAndUserId(1L, 20L);
        verify(eventPublisher).publishEvent(new MemberRemovedEvent(1L, "Nhom OOP", 20L, 10L));
    }

    @Test
    @DisplayName("leaveGroup — truong nhom khong duoc roi nhom")
    void leaveGroup_leaderCannotLeave() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 10L)).thenReturn(true);

        assertThatThrownBy(() -> groupService.leaveGroup(1L, 10L))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("Trưởng nhóm không thể rời nhóm");
    }

    @Test
    @DisplayName("leaveGroup — thanh vien roi nhom thanh cong va phat MemberLeftEvent")
    void leaveGroup_memberSuccess() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 20L)).thenReturn(true);

        groupService.leaveGroup(1L, 20L);

        verify(groupMemberRepository).deleteByGroupIdAndUserId(1L, 20L);
        verify(eventPublisher).publishEvent(new MemberLeftEvent(1L, "Nhom OOP", 20L));
    }
}
