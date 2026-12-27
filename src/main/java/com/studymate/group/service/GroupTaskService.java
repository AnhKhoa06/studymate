package com.studymate.group.service;

import com.studymate.group.dto.GroupTaskCreateRequest;
import com.studymate.group.dto.GroupTaskDto;
import com.studymate.group.dto.GroupTaskUpdateRequest;
import com.studymate.group.entity.TaskSourceType;

import java.util.List;

public interface GroupTaskService {

    List<GroupTaskDto> getTasks(Long groupId, Long viewerUserId, boolean pendingOnly);

    GroupTaskDto createTask(Long groupId, Long creatorUserId, GroupTaskCreateRequest request, TaskSourceType sourceType);

    List<GroupTaskDto> createTasksBatch(Long groupId, Long creatorUserId, List<GroupTaskCreateRequest> requests, TaskSourceType sourceType);

    GroupTaskDto updateTask(Long groupId, Long taskId, Long actorUserId, GroupTaskUpdateRequest request);

    GroupTaskDto toggleTask(Long groupId, Long taskId, Long actorUserId);

    void deleteTask(Long groupId, Long taskId, Long actorUserId);

    long countPendingTasks(Long groupId);

    class TaskNotFoundException extends RuntimeException {
        public TaskNotFoundException(String message) {
            super(message);
        }
    }
}
