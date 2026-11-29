package com.studymate.group;

import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.service.GroupServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupServiceTest {

    @Mock
    private StudyGroupRepository studyGroupRepository;

    @Mock
    private GroupMemberRepository groupMemberRepository;

    @InjectMocks
    private GroupServiceImpl groupService;

    private StudyGroup sampleGroup;

    @BeforeEach
    void setUp() {
        sampleGroup = new StudyGroup();
        sampleGroup.setId(1L);
        sampleGroup.setName("Nhom OOP");
        sampleGroup.setSubjectCode("INT2204");
        sampleGroup.setSubjectName("Phat trien phan mem huong doi tuong");
        sampleGroup.setMaxMembers(10);
        sampleGroup.setLeaderId(10L);
        sampleGroup.setCreatedAt(LocalDateTime.now());
        sampleGroup.setUpdatedAt(LocalDateTime.now());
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
    @DisplayName("getMemberUserIds — nhom khong ton tai tra danh sach rong")
    void getMemberUserIds_unknownGroup_returnsEmpty() {
        when(groupMemberRepository.findUserIdsByGroupId(99L)).thenReturn(List.of());

        assertThat(groupService.getMemberUserIds(99L)).isEmpty();
    }

    @Test
    @DisplayName("findById — nhom ton tai tra GroupSummaryDto dung truong")
    void findById_existingGroup_returnsSummary() {
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(sampleGroup));
        when(groupMemberRepository.countByGroupId(1L)).thenReturn(3);

        Optional<GroupSummaryDto> result = groupService.findById(1L);

        assertThat(result).isPresent();
        GroupSummaryDto dto = result.get();
        assertThat(dto.id()).isEqualTo(1L);
        assertThat(dto.name()).isEqualTo("Nhom OOP");
        assertThat(dto.subjectCode()).isEqualTo("INT2204");
        assertThat(dto.maxMembers()).isEqualTo(10);
        assertThat(dto.currentMemberCount()).isEqualTo(3);
        assertThat(dto.leaderId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("findById — nhom khong ton tai tra Optional.empty()")
    void findById_unknownGroup_returnsEmpty() {
        when(studyGroupRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(groupService.findById(99L)).isEmpty();
    }
}
