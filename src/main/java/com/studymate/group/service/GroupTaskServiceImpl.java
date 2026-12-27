package com.studymate.group.service;

import com.studymate.group.dto.GroupTaskCreateRequest;
import com.studymate.group.dto.GroupTaskDto;
import com.studymate.group.dto.GroupTaskUpdateRequest;
import com.studymate.group.entity.GroupTask;
import com.studymate.group.entity.TaskSourceType;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.GroupTaskRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.ProfileService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class GroupTaskServiceImpl implements GroupTaskService {

    private final GroupTaskRepository groupTaskRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final ProfileService profileService;

    public GroupTaskServiceImpl(GroupTaskRepository groupTaskRepository,
                                StudyGroupRepository studyGroupRepository,
                                GroupMemberRepository groupMemberRepository,
                                ProfileService profileService) {
        this.groupTaskRepository = groupTaskRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.profileService = profileService;
    }

    @Override
    public List<GroupTaskDto> getTasks(Long groupId, Long viewerUserId, boolean pendingOnly) {
        requireGroupExists(groupId);
        requireMember(groupId, viewerUserId);

        List<GroupTask> tasks = pendingOnly
                ? groupTaskRepository.findByGroupIdAndCompletedFalseOrderByDueDateAscCreatedAtDesc(groupId)
                : groupTaskRepository.findByGroupIdOrderByCompletedAscDueDateAscCreatedAtDesc(groupId);

        if (tasks.isEmpty()) {
            return List.of();
        }

        Set<Long> assigneeIds = new LinkedHashSet<>();
        for (GroupTask t : tasks) {
            if (t.getAssigneeUserId() != null) {
                assigneeIds.add(t.getAssigneeUserId());
            }
        }
        Map<Long, String> nameMap = loadUserNames(assigneeIds);
        return tasks.stream().map(t -> toDto(t, nameMap)).toList();
    }

    @Override
    @Transactional
    public GroupTaskDto createTask(Long groupId, Long creatorUserId, GroupTaskCreateRequest request, TaskSourceType sourceType) {
        requireGroupExists(groupId);
        requireMember(groupId, creatorUserId);

        String title = request.getTitle() != null ? request.getTitle().trim() : "";
        if (title.isEmpty()) {
            throw new GroupService.GroupRuleException("Nội dung công việc không được để trống");
        }
        if (title.length() > 255) {
            throw new GroupService.GroupRuleException("Nội dung công việc tối đa 255 ký tự");
        }
        validateAssignee(groupId, request.getAssigneeUserId());

        LocalDateTime now = LocalDateTime.now();
        GroupTask task = new GroupTask();
        task.setGroupId(groupId);
        task.setTitle(title);
        task.setAssigneeUserId(request.getAssigneeUserId());
        task.setDueDate(request.getDueDate());
        task.setCompleted(false);
        task.setSourceType(sourceType != null ? sourceType : TaskSourceType.MANUAL);
        task.setCreatedByUserId(creatorUserId);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);

        GroupTask saved = groupTaskRepository.save(task);
        Map<Long, String> nameMap = saved.getAssigneeUserId() != null
                ? loadUserNames(Set.of(saved.getAssigneeUserId()))
                : Map.of();
        return toDto(saved, nameMap);
    }

    @Override
    @Transactional
    public List<GroupTaskDto> createTasksBatch(Long groupId, Long creatorUserId,
                                               List<GroupTaskCreateRequest> requests,
                                               TaskSourceType sourceType) {
        requireGroupExists(groupId);
        requireMember(groupId, creatorUserId);

        if (requests == null || requests.isEmpty()) {
            throw new GroupService.GroupRuleException("Chưa có công việc nào để lưu");
        }

        LocalDateTime now = LocalDateTime.now();
        List<GroupTask> toSave = new ArrayList<>();
        Set<Long> assigneeIds = new LinkedHashSet<>();

        for (GroupTaskCreateRequest req : requests) {
            if (req == null) {
                continue;
            }
            String title = req.getTitle() != null ? req.getTitle().trim() : "";
            if (title.isEmpty()) {
                continue;
            }
            if (title.length() > 255) {
                title = title.substring(0, 255);
            }
            validateAssignee(groupId, req.getAssigneeUserId());

            GroupTask task = new GroupTask();
            task.setGroupId(groupId);
            task.setTitle(title);
            task.setAssigneeUserId(req.getAssigneeUserId());
            task.setDueDate(req.getDueDate());
            task.setCompleted(false);
            task.setSourceType(sourceType != null ? sourceType : TaskSourceType.MANUAL);
            task.setCreatedByUserId(creatorUserId);
            task.setCreatedAt(now);
            task.setUpdatedAt(now);
            toSave.add(task);

            if (req.getAssigneeUserId() != null) {
                assigneeIds.add(req.getAssigneeUserId());
            }
        }

        if (toSave.isEmpty()) {
            throw new GroupService.GroupRuleException("Vui lòng nhập ít nhất một công việc hợp lệ");
        }

        List<GroupTask> saved = groupTaskRepository.saveAll(toSave);
        Map<Long, String> nameMap = loadUserNames(assigneeIds);
        return saved.stream().map(t -> toDto(t, nameMap)).toList();
    }

    @Override
    @Transactional
    public GroupTaskDto updateTask(Long groupId, Long taskId, Long actorUserId, GroupTaskUpdateRequest request) {
        requireGroupExists(groupId);
        requireMember(groupId, actorUserId);

        GroupTask task = groupTaskRepository.findByIdAndGroupId(taskId, groupId)
                .orElseThrow(() -> new TaskNotFoundException("Không tìm thấy công việc trong nhóm"));

        String title = request.getTitle() != null ? request.getTitle().trim() : "";
        if (title.isEmpty()) {
            throw new GroupService.GroupRuleException("Nội dung công việc không được để trống");
        }
        if (title.length() > 255) {
            throw new GroupService.GroupRuleException("Nội dung công việc tối đa 255 ký tự");
        }
        validateAssignee(groupId, request.getAssigneeUserId());

        task.setTitle(title);
        task.setAssigneeUserId(request.getAssigneeUserId());
        task.setDueDate(request.getDueDate());
        task.setUpdatedAt(LocalDateTime.now());

        GroupTask saved = groupTaskRepository.save(task);
        Map<Long, String> nameMap = saved.getAssigneeUserId() != null
                ? loadUserNames(Set.of(saved.getAssigneeUserId()))
                : Map.of();
        return toDto(saved, nameMap);
    }

    @Override
    @Transactional
    public GroupTaskDto toggleTask(Long groupId, Long taskId, Long actorUserId) {
        requireGroupExists(groupId);
        requireMember(groupId, actorUserId);

        GroupTask task = groupTaskRepository.findByIdAndGroupId(taskId, groupId)
                .orElseThrow(() -> new TaskNotFoundException("Không tìm thấy công việc trong nhóm"));

        task.setCompleted(!task.isCompleted());
        task.setUpdatedAt(LocalDateTime.now());

        GroupTask saved = groupTaskRepository.save(task);
        Map<Long, String> nameMap = saved.getAssigneeUserId() != null
                ? loadUserNames(Set.of(saved.getAssigneeUserId()))
                : Map.of();
        return toDto(saved, nameMap);
    }

    @Override
    @Transactional
    public void deleteTask(Long groupId, Long taskId, Long actorUserId) {
        requireGroupExists(groupId);
        requireMember(groupId, actorUserId);

        GroupTask task = groupTaskRepository.findByIdAndGroupId(taskId, groupId)
                .orElseThrow(() -> new TaskNotFoundException("Không tìm thấy công việc trong nhóm"));
        groupTaskRepository.delete(task);
    }

    @Override
    public long countPendingTasks(Long groupId) {
        return groupTaskRepository.countByGroupIdAndCompletedFalse(groupId);
    }

    private void requireGroupExists(Long groupId) {
        if (!studyGroupRepository.existsById(groupId)) {
            throw new GroupService.GroupNotFoundException("Không tìm thấy nhóm học");
        }
    }

    private void requireMember(Long groupId, Long userId) {
        if (userId == null || !groupMemberRepository.existsByGroupIdAndUserId(groupId, userId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới có quyền thao tác với công việc của nhóm");
        }
    }

    private void validateAssignee(Long groupId, Long assigneeUserId) {
        if (assigneeUserId != null && !groupMemberRepository.existsByGroupIdAndUserId(groupId, assigneeUserId)) {
            throw new GroupService.GroupRuleException("Người được phân công phải là thành viên của nhóm");
        }
    }

    private GroupTaskDto toDto(GroupTask t, Map<Long, String> nameMap) {
        String assigneeName = t.getAssigneeUserId() != null
                ? nameMap.getOrDefault(t.getAssigneeUserId(), "Sinh viên #" + t.getAssigneeUserId())
                : null;
        return new GroupTaskDto(
                t.getId(),
                t.getGroupId(),
                t.getTitle(),
                t.getAssigneeUserId(),
                assigneeName,
                t.getDueDate(),
                t.isCompleted(),
                t.getSourceType(),
                t.getCreatedByUserId(),
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }

    private Map<Long, String> loadUserNames(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> result = new HashMap<>();
        for (ProfileViewDto dto : profileService.getProfilesByUserIds(userIds)) {
            result.put(dto.userId(), dto.fullName());
        }
        for (Long uid : userIds) {
            if (!result.containsKey(uid)) {
                try {
                    result.put(uid, profileService.getProfileForUser(uid).fullName());
                } catch (IllegalArgumentException ignored) {
                    // Bo qua neu user khong ton tai
                }
            }
        }
        return result;
    }
}
