package com.studymate.group.repository;

import com.studymate.group.entity.GroupTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupTaskRepository extends JpaRepository<GroupTask, Long> {

    List<GroupTask> findByGroupIdOrderByCompletedAscDueDateAscCreatedAtDesc(Long groupId);

    List<GroupTask> findByGroupIdAndCompletedFalseOrderByDueDateAscCreatedAtDesc(Long groupId);

    Optional<GroupTask> findByIdAndGroupId(Long id, Long groupId);

    long countByGroupIdAndCompletedFalse(Long groupId);
}
