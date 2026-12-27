package com.studymate.group;

import com.studymate.chat.entity.ChatMessage;
import com.studymate.chat.repository.ChatMessageRepository;
import com.studymate.chat.repository.NotificationRepository;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.entity.GroupMember;
import com.studymate.group.entity.GroupSchedulePoll;
import com.studymate.group.entity.GroupSchedulePollOption;
import com.studymate.group.entity.PollStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.GroupSchedulePollOptionRepository;
import com.studymate.group.repository.GroupSchedulePollRepository;
import com.studymate.group.repository.GroupSchedulePollVoteRepository;
import com.studymate.group.repository.GroupTaskRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GroupWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private GroupTaskRepository taskRepository;

    @Autowired
    private GroupSchedulePollRepository pollRepository;

    @Autowired
    private GroupSchedulePollOptionRepository optionRepository;

    @Autowired
    private GroupSchedulePollVoteRepository voteRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User leader;
    private User member;
    private User outsider;
    private StudyGroup group;

    @BeforeEach
    void setUp() {
        cleanAll();
        leader = createUser("leader.wf@studymate.test", "Truong Nhom");
        member = createUser("member.wf@studymate.test", "Thanh Vien");
        outsider = createUser("outsider.wf@studymate.test", "Nguoi Ngoai");

        LocalDateTime now = LocalDateTime.now();
        group = new StudyGroup();
        group.setName("Nhom Tich Hop 833");
        group.setSubjectCode("INT2204");
        group.setSubjectName("OOP");
        group.setMaxMembers(5);
        group.setLeaderId(leader.getId());
        group.setCreatedAt(now);
        group.setUpdatedAt(now);
        group = studyGroupRepository.save(group);

        addMember(group, leader);
        addMember(group, member);
    }

    @AfterEach
    void tearDown() {
        cleanAll();
    }

    @Test
    @DisplayName("Chua dang nhap goi API task hoac AI checklist bi chuyen huong login")
    void unauthenticated_isRedirected() throws Exception {
        mockMvc.perform(get("/groups/" + group.getId() + "/tasks/api"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("Nguoi ngoai nhom bi 403 khi goi AI checklist va tasks API")
    void outsider_isForbiddenOnAiAndTasks() throws Exception {
        mockMvc.perform(post("/chat/" + group.getId() + "/ai-checklist/preview")
                        .with(user(asPrincipal(outsider)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/groups/" + group.getId() + "/tasks/api")
                        .with(user(asPrincipal(outsider))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Case 1: Duoi 3 tin nhan thi AI checklist bao thieu du lieu")
    void aiChecklistPreview_underThreeMessages_returnsInsufficientData() throws Exception {
        addChatMessage(group.getId(), leader.getId(), "Chao ca nhom", 1);
        addChatMessage(group.getId(), member.getId(), "Toi nay hop nhe", 2);

        mockMvc.perform(post("/chat/" + group.getId() + "/ai-checklist/preview")
                        .with(user(asPrincipal(member)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enoughData").value(false))
                .andExpect(jsonPath("$.message", containsString("3 tin nhắn")));
    }

    @Test
    @DisplayName("Case 2: Du 3 tin nhan thi AI tra danh sach de sua va luu duoc vao group_tasks")
    void aiChecklistPreviewAndSave_succeedsForMember() throws Exception {
        addChatMessage(group.getId(), leader.getId(), "Huy lam slide chuong 3", 1);
        addChatMessage(group.getId(), member.getId(), "Khoa chuan bi demo code", 2);
        addChatMessage(group.getId(), leader.getId(), "Thu 5 nop ban nhap nhe", 3);

        mockMvc.perform(post("/chat/" + group.getId() + "/ai-checklist/preview")
                        .with(user(asPrincipal(member)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enoughData").value(true))
                .andExpect(jsonPath("$.items").isArray());

        String payload = """
                {
                  "postSummaryToChat": true,
                  "tasks": [
                    { "title": "Hoan thien slide chuong 3", "assigneeUserId": %d, "dueDate": "2026-12-30" }
                  ]
                }
                """.formatted(member.getId());

        mockMvc.perform(post("/chat/" + group.getId() + "/ai-checklist/save")
                        .with(user(asPrincipal(leader)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.savedCount").value(1))
                .andExpect(jsonPath("$.tasks[0].sourceType").value("AI_SUMMARY"));
    }

    @Test
    @DisplayName("Truong nhom chot lich poll dieu huong sang /bookings voi tham so pre-fill")
    void finalizePoll_redirectsToBookingsWithPrefillParams() throws Exception {
        GroupSchedulePoll poll = new GroupSchedulePoll();
        poll.setGroupId(group.getId());
        poll.setTitle("Chot gio on thi");
        poll.setStatus(PollStatus.OPEN);
        poll.setCreatedByUserId(leader.getId());
        poll.setCreatedAt(LocalDateTime.now());
        poll = pollRepository.save(poll);

        GroupSchedulePollOption opt = new GroupSchedulePollOption();
        opt.setPollId(poll.getId());
        opt.setMeetingDate(LocalDate.of(2026, 12, 29));
        opt.setStartTime(LocalTime.of(14, 0));
        opt.setEndTime(LocalTime.of(16, 0));
        opt = optionRepository.save(opt);

        // Thanh vien thuong khong duoc chot lich -> 403
        mockMvc.perform(post("/groups/" + group.getId() + "/polls/" + poll.getId() + "/finalize")
                        .param("optionId", String.valueOf(opt.getId()))
                        .with(user(asPrincipal(member)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Truong nhom chot lich -> redirect sang /bookings kem groupId, date, startTime, endTime
        mockMvc.perform(post("/groups/" + group.getId() + "/polls/" + poll.getId() + "/finalize")
                        .param("optionId", String.valueOf(opt.getId()))
                        .with(user(asPrincipal(leader)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/bookings?groupId=" + group.getId()
                        + "&date=2026-12-29&startTime=14%3A00&endTime=16%3A00"));
    }

    private void cleanAll() {
        notificationRepository.deleteAll();
        chatMessageRepository.deleteAll();
        voteRepository.deleteAll();
        optionRepository.deleteAll();
        pollRepository.deleteAll();
        taskRepository.deleteAll();
        groupMemberRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Secret123!"));
        u.setFullName(fullName);
        u.setRole(Role.STUDENT);
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        return userRepository.save(u);
    }

    private void addMember(StudyGroup g, User u) {
        GroupMember gm = new GroupMember();
        gm.setGroup(g);
        gm.setUserId(u.getId());
        gm.setJoinedAt(LocalDateTime.now());
        groupMemberRepository.save(gm);
    }

    private void addChatMessage(Long groupId, Long senderId, String content, int offsetMinutes) {
        ChatMessage m = new ChatMessage();
        m.setGroupId(groupId);
        m.setSenderId(senderId);
        m.setContent(content);
        m.setSentAt(LocalDateTime.now().plusMinutes(offsetMinutes));
        chatMessageRepository.save(m);
    }

    private CurrentUser asPrincipal(User u) {
        return new CurrentUser(
                u.getId(),
                u.getEmail(),
                u.getPasswordHash(),
                u.getFullName(),
                u.getRole(),
                true,
                List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))
        );
    }
}
