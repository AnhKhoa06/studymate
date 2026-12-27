package com.studymate.group;

import com.studymate.group.dto.GroupTaskCreateRequest;
import com.studymate.group.dto.GroupTaskDto;
import com.studymate.group.entity.GroupTask;
import com.studymate.group.entity.TaskSourceType;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.GroupTaskRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.group.service.GroupService;
import com.studymate.group.service.GroupTaskServiceImpl;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupTaskServiceTest {

    @Mock
    private GroupTaskRepository taskRepository;

    @Mock
    private StudyGroupRepository studyGroupRepository;

    @Mock
    private GroupMemberRepository groupMemberRepository;

    @Mock
    private ProfileService profileService;

    @InjectMocks
    private GroupTaskServiceImpl taskService;

    @Test
    @DisplayName("Nguoi ngoai nhom khong duoc xem hoac tao task")
    void outsider_isDenied() {
        when(studyGroupRepository.existsById(1L)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 99L)).thenReturn(false);

        assertThatThrownBy(() -> taskService.getTasks(1L, 99L, false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Khong cho phan cong cong viec cho nguoi ngoai nhom")
    void createTask_rejectsNonMemberAssignee() {
        when(studyGroupRepository.existsById(1L)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 10L)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 88L)).thenReturn(false);

        GroupTaskCreateRequest req = new GroupTaskCreateRequest();
        req.setTitle("Lam bao cao");
        req.setAssigneeUserId(88L);

        assertThatThrownBy(() -> taskService.createTask(1L, 10L, req, TaskSourceType.MANUAL))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("thành viên");
    }

    @Test
    @DisplayName("Luu hang loat checklist AI danh dau sourceType la AI_SUMMARY")
    void createTasksBatch_savesWithAiSummarySource() {
        when(studyGroupRepository.existsById(1L)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 10L)).thenReturn(true);
        when(taskRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<GroupTask> list = inv.getArgument(0);
            for (int i = 0; i < list.size(); i++) {
                list.get(i).setId((long) (i + 1));
            }
            return list;
        });

        GroupTaskCreateRequest r1 = new GroupTaskCreateRequest();
        r1.setTitle("Doc tai lieu chuong 4");
        r1.setDueDate(LocalDate.of(2026, 12, 30));

        List<GroupTaskDto> saved = taskService.createTasksBatch(1L, 10L, List.of(r1), TaskSourceType.AI_SUMMARY);

        assertThat(saved).hasSize(1);
        assertThat(saved.getFirst().sourceType()).isEqualTo(TaskSourceType.AI_SUMMARY);
        assertThat(saved.getFirst().completed()).isFalse();
    }

    @Test
    @DisplayName("Toggle task dao trang thai completed")
    void toggleTask_flipsCompleted() {
        GroupTask task = new GroupTask();
        task.setId(5L);
        task.setGroupId(1L);
        task.setTitle("Test task");
        task.setCompleted(false);

        when(studyGroupRepository.existsById(1L)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 10L)).thenReturn(true);
        when(taskRepository.findByIdAndGroupId(5L, 1L)).thenReturn(Optional.of(task));
        when(taskRepository.save(any(GroupTask.class))).thenAnswer(inv -> inv.getArgument(0));

        GroupTaskDto dto = taskService.toggleTask(1L, 5L, 10L);
        assertThat(dto.completed()).isTrue();
    }
}
