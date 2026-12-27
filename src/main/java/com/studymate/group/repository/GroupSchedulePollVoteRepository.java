package com.studymate.group.repository;

import com.studymate.group.entity.GroupSchedulePollVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface GroupSchedulePollVoteRepository extends JpaRepository<GroupSchedulePollVote, Long> {

    List<GroupSchedulePollVote> findByOptionIdIn(Collection<Long> optionIds);

    @Modifying
    @Query("DELETE FROM GroupSchedulePollVote v WHERE v.optionId IN :optionIds AND v.userId = :userId")
    void deleteByOptionIdInAndUserId(@Param("optionIds") Collection<Long> optionIds, @Param("userId") Long userId);
}
