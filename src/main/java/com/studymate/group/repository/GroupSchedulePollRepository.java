package com.studymate.group.repository;

import com.studymate.group.entity.GroupSchedulePoll;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupSchedulePollRepository extends JpaRepository<GroupSchedulePoll, Long> {

    List<GroupSchedulePoll> findByGroupIdOrderByStatusAscCreatedAtDesc(Long groupId);

    Optional<GroupSchedulePoll> findByIdAndGroupId(Long id, Long groupId);
}
