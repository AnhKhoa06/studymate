package com.studymate.group;

import com.studymate.group.entity.GroupSchedulePoll;
import com.studymate.group.entity.GroupSchedulePollOption;
import com.studymate.group.entity.GroupSchedulePollVote;
import com.studymate.group.entity.GroupTask;
import com.studymate.group.entity.PollStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.entity.TaskSourceType;
import com.studymate.group.repository.GroupSchedulePollOptionRepository;
import com.studymate.group.repository.GroupSchedulePollRepository;
import com.studymate.group.repository.GroupSchedulePollVoteRepository;
import com.studymate.group.repository.GroupTaskRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class GroupTaskAndPollRepositoryTest {

    @Autowired
    private GroupTaskRepository taskRepository;

    @Autowired
    private GroupSchedulePollRepository pollRepository;

    @Autowired
    private GroupSchedulePollOptionRepository optionRepository;

    @Autowired
    private GroupSchedulePollVoteRepository voteRepository;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private UserRepository userRepository;

    private User user;
    private StudyGroup group;

    @BeforeEach
    void setUp() {
        voteRepository.deleteAll();
        optionRepository.deleteAll();
        pollRepository.deleteAll();
        taskRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();

        LocalDateTime now = LocalDateTime.now();
        user = new User();
        user.setEmail("task.repo@studymate.test");
        user.setPasswordHash("hashed");
        user.setFullName("Huy Repo");
        user.setRole(Role.STUDENT);
        user.setEnabled(true);
        user.setCreatedAt(now);
        user = userRepository.save(user);

        group = new StudyGroup();
        group.setName("Nhom Checklist");
        group.setSubjectCode("INT2204");
        group.setSubjectName("OOP");
        group.setMaxMembers(5);
        group.setLeaderId(user.getId());
        group.setCreatedAt(now);
        group.setUpdatedAt(now);
        group = studyGroupRepository.save(group);
    }

    @Test
    @DisplayName("Loc task chua hoan thanh va dem so task pending dung")
    void findTasks_filtersPendingCorrectly() {
        LocalDateTime now = LocalDateTime.now();
        GroupTask t1 = new GroupTask();
        t1.setGroupId(group.getId());
        t1.setTitle("Chuan bi slide");
        t1.setCompleted(false);
        t1.setSourceType(TaskSourceType.AI_SUMMARY);
        t1.setCreatedByUserId(user.getId());
        t1.setCreatedAt(now);
        t1.setUpdatedAt(now);
        taskRepository.save(t1);

        GroupTask t2 = new GroupTask();
        t2.setGroupId(group.getId());
        t2.setTitle("Da xong demo");
        t2.setCompleted(true);
        t2.setSourceType(TaskSourceType.MANUAL);
        t2.setCreatedByUserId(user.getId());
        t2.setCreatedAt(now);
        t2.setUpdatedAt(now);
        taskRepository.save(t2);

        List<GroupTask> pending = taskRepository.findByGroupIdAndCompletedFalseOrderByDueDateAscCreatedAtDesc(group.getId());
        assertThat(pending).hasSize(1);
        assertThat(pending.getFirst().getTitle()).isEqualTo("Chuan bi slide");
        assertThat(taskRepository.countByGroupIdAndCompletedFalse(group.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Luu poll, option va xoa vote theo user hoat dong dung")
    void pollVotes_saveAndDeleteByUser() {
        GroupSchedulePoll poll = new GroupSchedulePoll();
        poll.setGroupId(group.getId());
        poll.setTitle("Hop tuan nay");
        poll.setStatus(PollStatus.OPEN);
        poll.setCreatedByUserId(user.getId());
        poll.setCreatedAt(LocalDateTime.now());
        poll = pollRepository.save(poll);

        GroupSchedulePollOption opt = new GroupSchedulePollOption();
        opt.setPollId(poll.getId());
        opt.setMeetingDate(LocalDate.of(2026, 12, 28));
        opt.setStartTime(LocalTime.of(9, 0));
        opt.setEndTime(LocalTime.of(11, 0));
        opt = optionRepository.save(opt);

        GroupSchedulePollVote vote = new GroupSchedulePollVote();
        vote.setOptionId(opt.getId());
        vote.setUserId(user.getId());
        vote.setCreatedAt(LocalDateTime.now());
        voteRepository.save(vote);

        assertThat(voteRepository.findByOptionIdIn(List.of(opt.getId()))).hasSize(1);

        voteRepository.deleteByOptionIdInAndUserId(List.of(opt.getId()), user.getId());
        assertThat(voteRepository.findByOptionIdIn(List.of(opt.getId()))).isEmpty();
    }
}
