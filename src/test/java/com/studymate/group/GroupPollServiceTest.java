package com.studymate.group;

import com.studymate.common.event.SchedulePollFinalizedEvent;
import com.studymate.group.dto.SchedulePollCreateRequest;
import com.studymate.group.dto.SchedulePollOptionDto;
import com.studymate.group.dto.SchedulePollOptionRequest;
import com.studymate.group.entity.GroupSchedulePoll;
import com.studymate.group.entity.GroupSchedulePollOption;
import com.studymate.group.entity.PollStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.GroupSchedulePollOptionRepository;
import com.studymate.group.repository.GroupSchedulePollRepository;
import com.studymate.group.repository.GroupSchedulePollVoteRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.group.service.GroupPollServiceImpl;
import com.studymate.group.service.GroupService;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupPollServiceTest {

    @Mock
    private GroupSchedulePollRepository pollRepository;

    @Mock
    private GroupSchedulePollOptionRepository optionRepository;

    @Mock
    private GroupSchedulePollVoteRepository voteRepository;

    @Mock
    private StudyGroupRepository studyGroupRepository;

    @Mock
    private GroupMemberRepository groupMemberRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private GroupPollServiceImpl pollService;

    @Test
    @DisplayName("Tu choi tao poll khi it hon 2 khung gio")
    void createPoll_rejectsLessThanTwoOptions() {
        StudyGroup group = sampleGroup(1L, 10L);
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(group));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 10L)).thenReturn(true);

        SchedulePollCreateRequest req = new SchedulePollCreateRequest();
        req.setTitle("Hop nhom");
        req.setOptions(List.of(optionReq(LocalDate.of(2026, 12, 28), 8, 10)));

        assertThatThrownBy(() -> pollService.createPoll(1L, 10L, req))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("2 đến 4");
    }

    @Test
    @DisplayName("Tu choi tao poll khi gio ket thuc khong sau gio bat dau")
    void createPoll_rejectsInvalidTimeRange() {
        StudyGroup group = sampleGroup(1L, 10L);
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(group));
        when(groupMemberRepository.existsByGroupIdAndUserId(1L, 10L)).thenReturn(true);

        SchedulePollCreateRequest req = new SchedulePollCreateRequest();
        req.setTitle("Hop nhom");
        req.setOptions(List.of(
                optionReq(LocalDate.of(2026, 12, 28), 10, 9),
                optionReq(LocalDate.of(2026, 12, 29), 14, 16)
        ));

        assertThatThrownBy(() -> pollService.createPoll(1L, 10L, req))
                .isInstanceOf(GroupService.GroupRuleException.class)
                .hasMessageContaining("sau giờ bắt đầu");
    }

    @Test
    @DisplayName("Thanh vien khong phai truong nhom khong duoc chot lich")
    void finalizePoll_deniesNonLeader() {
        StudyGroup group = sampleGroup(1L, 10L);
        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(group));

        assertThatThrownBy(() -> pollService.finalizePoll(1L, 5L, 20L, 100L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Truong nhom chot lich dong poll va phat SchedulePollFinalizedEvent")
    void finalizePoll_closesPollAndPublishesEvent() {
        StudyGroup group = sampleGroup(1L, 10L);
        GroupSchedulePoll poll = new GroupSchedulePoll();
        poll.setId(5L);
        poll.setGroupId(1L);
        poll.setTitle("Chot buoi on tap");
        poll.setStatus(PollStatus.OPEN);

        GroupSchedulePollOption opt = new GroupSchedulePollOption();
        opt.setId(100L);
        opt.setPollId(5L);
        opt.setMeetingDate(LocalDate.of(2026, 12, 28));
        opt.setStartTime(LocalTime.of(9, 0));
        opt.setEndTime(LocalTime.of(11, 0));

        when(studyGroupRepository.findById(1L)).thenReturn(Optional.of(group));
        when(pollRepository.findByIdAndGroupId(5L, 1L)).thenReturn(Optional.of(poll));
        when(optionRepository.findByIdAndPollId(100L, 5L)).thenReturn(Optional.of(opt));
        when(pollRepository.save(any(GroupSchedulePoll.class))).thenAnswer(inv -> inv.getArgument(0));

        SchedulePollOptionDto chosen = pollService.finalizePoll(1L, 5L, 10L, 100L);

        assertThat(poll.getStatus()).isEqualTo(PollStatus.CLOSED);
        assertThat(poll.getSelectedOptionId()).isEqualTo(100L);
        assertThat(chosen.selected()).isTrue();

        ArgumentCaptor<SchedulePollFinalizedEvent> captor = ArgumentCaptor.forClass(SchedulePollFinalizedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().groupId()).isEqualTo(1L);
        assertThat(captor.getValue().meetingDate()).isEqualTo(LocalDate.of(2026, 12, 28));
    }

    private StudyGroup sampleGroup(Long id, Long leaderId) {
        StudyGroup g = new StudyGroup();
        g.setId(id);
        g.setName("Nhom OOP");
        g.setLeaderId(leaderId);
        return g;
    }

    private SchedulePollOptionRequest optionReq(LocalDate date, int startHour, int endHour) {
        SchedulePollOptionRequest r = new SchedulePollOptionRequest();
        r.setMeetingDate(date);
        r.setStartTime(LocalTime.of(startHour, 0));
        r.setEndTime(LocalTime.of(endHour, 0));
        return r;
    }
}
