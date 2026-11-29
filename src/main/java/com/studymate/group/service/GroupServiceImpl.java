package com.studymate.group.service;

import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class GroupServiceImpl implements GroupService {

    private final StudyGroupRepository studyGroupRepository;
    private final GroupMemberRepository groupMemberRepository;

    // Dependency Injection qua constructor
    public GroupServiceImpl(StudyGroupRepository studyGroupRepository,
                            GroupMemberRepository groupMemberRepository) {
        this.studyGroupRepository = studyGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
    }

    @Override
    public boolean isGroupLeader(Long userId, Long groupId) {
        return studyGroupRepository.existsByIdAndLeaderId(groupId, userId);
    }

    @Override
    public List<Long> getMemberUserIds(Long groupId) {
        return groupMemberRepository.findUserIdsByGroupId(groupId);
    }

    @Override
    public Optional<GroupSummaryDto> findById(Long groupId) {
        return studyGroupRepository.findById(groupId)
                .map(this::toSummaryDto);
    }

    // --- Phuong thuc noi bo ---

    private GroupSummaryDto toSummaryDto(StudyGroup group) {
        int memberCount = groupMemberRepository.countByGroupId(group.getId());
        return new GroupSummaryDto(
                group.getId(),
                group.getName(),
                group.getSubjectCode(),
                group.getSubjectName(),
                group.getMaxMembers(),
                memberCount,
                group.getLeaderId()
        );
    }
}
