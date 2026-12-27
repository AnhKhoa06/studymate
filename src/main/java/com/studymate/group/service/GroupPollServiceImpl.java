package com.studymate.group.service;

import com.studymate.common.event.SchedulePollFinalizedEvent;
import com.studymate.group.dto.SchedulePollCreateRequest;
import com.studymate.group.dto.SchedulePollDto;
import com.studymate.group.dto.SchedulePollOptionDto;
import com.studymate.group.dto.SchedulePollOptionRequest;
import com.studymate.group.entity.GroupSchedulePoll;
import com.studymate.group.entity.GroupSchedulePollOption;
import com.studymate.group.entity.GroupSchedulePollVote;
import com.studymate.group.entity.PollStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.GroupSchedulePollOptionRepository;
import com.studymate.group.repository.GroupSchedulePollRepository;
import com.studymate.group.repository.GroupSchedulePollVoteRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.ProfileService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class GroupPollServiceImpl implements GroupPollService {

    private static final int MIN_OPTIONS = 2;
    private static final int MAX_OPTIONS = 4;

    private final GroupSchedulePollRepository pollRepository;
    private final GroupSchedulePollOptionRepository optionRepository;
    private final GroupSchedulePollVoteRepository voteRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final ProfileService profileService;
    private final ApplicationEventPublisher eventPublisher;

    public GroupPollServiceImpl(GroupSchedulePollRepository pollRepository,
                                GroupSchedulePollOptionRepository optionRepository,
                                GroupSchedulePollVoteRepository voteRepository,
                                StudyGroupRepository studyGroupRepository,
                                GroupMemberRepository groupMemberRepository,
                                ProfileService profileService,
                                ApplicationEventPublisher eventPublisher) {
        this.pollRepository = pollRepository;
        this.optionRepository = optionRepository;
        this.voteRepository = voteRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.profileService = profileService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public List<SchedulePollDto> getPolls(Long groupId, Long viewerUserId) {
        requireGroup(groupId);
        requireMember(groupId, viewerUserId);

        List<GroupSchedulePoll> polls = pollRepository.findByGroupIdOrderByStatusAscCreatedAtDesc(groupId);
        if (polls.isEmpty()) {
            return List.of();
        }

        List<Long> pollIds = polls.stream().map(GroupSchedulePoll::getId).toList();
        List<GroupSchedulePollOption> allOptions = optionRepository.findByPollIdInOrderByMeetingDateAscStartTimeAsc(pollIds);
        Map<Long, List<GroupSchedulePollOption>> optionsByPoll = new HashMap<>();
        List<Long> optionIds = new ArrayList<>();
        for (GroupSchedulePollOption opt : allOptions) {
            optionsByPoll.computeIfAbsent(opt.getPollId(), k -> new ArrayList<>()).add(opt);
            optionIds.add(opt.getId());
        }

        Map<Long, List<GroupSchedulePollVote>> votesByOption = new HashMap<>();
        Set<Long> voterIds = new LinkedHashSet<>();
        if (!optionIds.isEmpty()) {
            for (GroupSchedulePollVote v : voteRepository.findByOptionIdIn(optionIds)) {
                votesByOption.computeIfAbsent(v.getOptionId(), k -> new ArrayList<>()).add(v);
                voterIds.add(v.getUserId());
            }
        }
        Map<Long, String> nameMap = loadUserNames(voterIds);

        List<SchedulePollDto> result = new ArrayList<>();
        for (GroupSchedulePoll poll : polls) {
            List<GroupSchedulePollOption> opts = optionsByPoll.getOrDefault(poll.getId(), List.of());
            List<SchedulePollOptionDto> optDtos = new ArrayList<>();
            int maxVotes = 0;

            for (GroupSchedulePollOption opt : opts) {
                List<GroupSchedulePollVote> votes = votesByOption.getOrDefault(opt.getId(), List.of());
                boolean votedByMe = votes.stream().anyMatch(v -> v.getUserId().equals(viewerUserId));
                List<String> voterNames = votes.stream()
                        .map(v -> nameMap.getOrDefault(v.getUserId(), "Sinh viên #" + v.getUserId()))
                        .toList();
                int count = votes.size();
                if (count > maxVotes) {
                    maxVotes = count;
                }
                optDtos.add(new SchedulePollOptionDto(
                        opt.getId(),
                        opt.getMeetingDate(),
                        opt.getStartTime(),
                        opt.getEndTime(),
                        count,
                        votedByMe,
                        opt.getId().equals(poll.getSelectedOptionId()),
                        voterNames
                ));
            }

            result.add(new SchedulePollDto(
                    poll.getId(),
                    poll.getGroupId(),
                    poll.getTitle(),
                    poll.getStatus(),
                    poll.getSelectedOptionId(),
                    poll.getCreatedByUserId(),
                    poll.getCreatedAt(),
                    poll.getClosedAt(),
                    optDtos,
                    maxVotes
            ));
        }
        return result;
    }

    @Override
    @Transactional
    public SchedulePollDto createPoll(Long groupId, Long creatorUserId, SchedulePollCreateRequest request) {
        requireGroup(groupId);
        requireMember(groupId, creatorUserId);

        String title = request.getTitle() != null ? request.getTitle().trim() : "";
        if (title.isEmpty()) {
            throw new GroupService.GroupRuleException("Tiêu đề bình chọn không được để trống");
        }
        if (title.length() > 200) {
            throw new GroupService.GroupRuleException("Tiêu đề bình chọn tối đa 200 ký tự");
        }

        List<SchedulePollOptionRequest> validOptions = new ArrayList<>();
        if (request.getOptions() != null) {
            for (SchedulePollOptionRequest opt : request.getOptions()) {
                if (opt == null || (opt.getMeetingDate() == null && opt.getStartTime() == null && opt.getEndTime() == null)) {
                    continue;
                }
                if (opt.getMeetingDate() == null || opt.getStartTime() == null || opt.getEndTime() == null) {
                    throw new GroupService.GroupRuleException("Mỗi khung giờ đề xuất cần đủ ngày, giờ bắt đầu và giờ kết thúc");
                }
                if (!opt.getEndTime().isAfter(opt.getStartTime())) {
                    throw new GroupService.GroupRuleException("Giờ kết thúc phải sau giờ bắt đầu");
                }
                validOptions.add(opt);
            }
        }

        if (validOptions.size() < MIN_OPTIONS || validOptions.size() > MAX_OPTIONS) {
            throw new GroupService.GroupRuleException("Bình chọn cần từ " + MIN_OPTIONS + " đến " + MAX_OPTIONS + " khung giờ đề xuất");
        }

        GroupSchedulePoll poll = new GroupSchedulePoll();
        poll.setGroupId(groupId);
        poll.setTitle(title);
        poll.setStatus(PollStatus.OPEN);
        poll.setCreatedByUserId(creatorUserId);
        poll.setCreatedAt(LocalDateTime.now());
        GroupSchedulePoll savedPoll = pollRepository.save(poll);

        List<GroupSchedulePollOption> optionEntities = new ArrayList<>();
        for (SchedulePollOptionRequest optReq : validOptions) {
            GroupSchedulePollOption opt = new GroupSchedulePollOption();
            opt.setPollId(savedPoll.getId());
            opt.setMeetingDate(optReq.getMeetingDate());
            opt.setStartTime(optReq.getStartTime());
            opt.setEndTime(optReq.getEndTime());
            optionEntities.add(opt);
        }
        List<GroupSchedulePollOption> savedOptions = optionRepository.saveAll(optionEntities);

        List<SchedulePollOptionDto> optionDtos = savedOptions.stream()
                .map(o -> new SchedulePollOptionDto(o.getId(), o.getMeetingDate(), o.getStartTime(), o.getEndTime(),
                        0, false, false, List.of()))
                .toList();

        return new SchedulePollDto(
                savedPoll.getId(),
                savedPoll.getGroupId(),
                savedPoll.getTitle(),
                savedPoll.getStatus(),
                null,
                savedPoll.getCreatedByUserId(),
                savedPoll.getCreatedAt(),
                null,
                optionDtos,
                0
        );
    }

    @Override
    @Transactional
    public void submitVotes(Long groupId, Long pollId, Long userId, List<Long> selectedOptionIds) {
        requireGroup(groupId);
        requireMember(groupId, userId);

        GroupSchedulePoll poll = pollRepository.findByIdAndGroupId(pollId, groupId)
                .orElseThrow(() -> new PollNotFoundException("Không tìm thấy bình chọn lịch họp"));
        if (poll.getStatus() != PollStatus.OPEN) {
            throw new GroupService.GroupRuleException("Bình chọn đã đóng, không thể thay đổi lựa chọn");
        }

        List<GroupSchedulePollOption> pollOptions = optionRepository.findByPollIdOrderByMeetingDateAscStartTimeAsc(pollId);
        Set<Long> validOptionIds = new HashSet<>();
        for (GroupSchedulePollOption opt : pollOptions) {
            validOptionIds.add(opt.getId());
        }

        if (!validOptionIds.isEmpty()) {
            voteRepository.deleteByOptionIdInAndUserId(validOptionIds, userId);
        }

        if (selectedOptionIds != null && !selectedOptionIds.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            Set<Long> distinctIds = new LinkedHashSet<>(selectedOptionIds);
            List<GroupSchedulePollVote> votes = new ArrayList<>();
            for (Long optId : distinctIds) {
                if (!validOptionIds.contains(optId)) {
                    throw new GroupService.GroupRuleException("Khung giờ bình chọn không hợp lệ");
                }
                GroupSchedulePollVote vote = new GroupSchedulePollVote();
                vote.setOptionId(optId);
                vote.setUserId(userId);
                vote.setCreatedAt(now);
                votes.add(vote);
            }
            voteRepository.saveAll(votes);
        }
    }

    @Override
    @Transactional
    public SchedulePollOptionDto finalizePoll(Long groupId, Long pollId, Long leaderId, Long optionId) {
        StudyGroup group = requireGroup(groupId);
        if (!group.getLeaderId().equals(leaderId)) {
            throw new AccessDeniedException("Chỉ trưởng nhóm mới có quyền chốt lịch họp");
        }

        GroupSchedulePoll poll = pollRepository.findByIdAndGroupId(pollId, groupId)
                .orElseThrow(() -> new PollNotFoundException("Không tìm thấy bình chọn lịch họp"));
        if (poll.getStatus() != PollStatus.OPEN) {
            throw new GroupService.GroupRuleException("Bình chọn này đã được chốt trước đó");
        }

        GroupSchedulePollOption chosen = optionRepository.findByIdAndPollId(optionId, pollId)
                .orElseThrow(() -> new GroupService.GroupRuleException("Khung giờ được chọn không thuộc bình chọn này"));

        poll.setStatus(PollStatus.CLOSED);
        poll.setSelectedOptionId(chosen.getId());
        poll.setClosedAt(LocalDateTime.now());
        pollRepository.save(poll);

        // Phát sự kiện để NotificationEventListener (module chat) gửi thông báo cho cả nhóm
        eventPublisher.publishEvent(new SchedulePollFinalizedEvent(
                group.getId(),
                group.getName(),
                poll.getId(),
                poll.getTitle(),
                chosen.getMeetingDate(),
                chosen.getStartTime(),
                chosen.getEndTime(),
                leaderId
        ));

        return new SchedulePollOptionDto(
                chosen.getId(),
                chosen.getMeetingDate(),
                chosen.getStartTime(),
                chosen.getEndTime(),
                0,
                false,
                true,
                List.of()
        );
    }

    private StudyGroup requireGroup(Long groupId) {
        return studyGroupRepository.findById(groupId)
                .orElseThrow(() -> new GroupService.GroupNotFoundException("Không tìm thấy nhóm học"));
    }

    private void requireMember(Long groupId, Long userId) {
        if (userId == null || !groupMemberRepository.existsByGroupIdAndUserId(groupId, userId)) {
            throw new AccessDeniedException("Chỉ thành viên nhóm mới có quyền xem và bình chọn lịch họp");
        }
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
