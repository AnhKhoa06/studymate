package com.studymate.group.repository;

import com.studymate.group.entity.GroupSchedulePollOption;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GroupSchedulePollOptionRepository extends JpaRepository<GroupSchedulePollOption, Long> {

    List<GroupSchedulePollOption> findByPollIdOrderByMeetingDateAscStartTimeAsc(Long pollId);

    List<GroupSchedulePollOption> findByPollIdInOrderByMeetingDateAscStartTimeAsc(Collection<Long> pollIds);

    Optional<GroupSchedulePollOption> findByIdAndPollId(Long id, Long pollId);
}
