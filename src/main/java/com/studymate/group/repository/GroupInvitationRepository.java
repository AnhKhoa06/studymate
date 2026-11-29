package com.studymate.group.repository;

import com.studymate.group.entity.GroupInvitation;
import com.studymate.group.entity.InvitationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupInvitationRepository extends JpaRepository<GroupInvitation, Long> {

    boolean existsByGroupIdAndInvitedUserId(Long groupId, Long invitedUserId);

    Optional<GroupInvitation> findByGroupIdAndInvitedUserId(Long groupId, Long invitedUserId);

    @EntityGraph(attributePaths = {"group"})
    Page<GroupInvitation> findByInvitedUserIdAndStatusOrderByCreatedAtDesc(
            Long invitedUserId, InvitationStatus status, Pageable pageable);

    List<GroupInvitation> findByGroupIdAndStatusOrderByCreatedAtDesc(
            Long groupId, InvitationStatus status);

    @EntityGraph(attributePaths = {"group"})
    Optional<GroupInvitation> findWithGroupById(Long id);
}
