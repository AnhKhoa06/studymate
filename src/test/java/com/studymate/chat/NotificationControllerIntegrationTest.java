package com.studymate.chat;

import com.studymate.chat.entity.Notification;
import com.studymate.chat.entity.NotificationType;
import com.studymate.chat.repository.NotificationRepository;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.entity.GroupMember;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.room.event.BookingApprovedEvent;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @AfterEach
    void tearDown() {
        notificationRepository.deleteAll();
        groupMemberRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Chưa đăng nhập vào /notifications bị chuyển hướng về /login")
    void unauthenticatedAccess_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/notifications"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("Người dùng chỉ xem và đánh dấu đã đọc thông báo của chính mình (403 với thông báo người khác)")
    void ownershipCheck_andMarkAsRead() throws Exception {
        User userA = createUser("notif.a@studymate.test", "User A");
        User userB = createUser("notif.b@studymate.test", "User B");

        Notification notifB = new Notification();
        notifB.setUserId(userB.getId());
        notifB.setType(NotificationType.INVITATION_SENT);
        notifB.setTitle("Thong bao cua B");
        notifB.setBody("Noi dung cua B");
        notifB.setRead(false);
        notifB.setCreatedAt(LocalDateTime.now());
        notifB = notificationRepository.save(notifB);

        // User A khong duoc danh dau da doc thong bao cua User B
        mockMvc.perform(post("/notifications/" + notifB.getId() + "/read")
                        .with(user(toPrincipal(userA))).with(csrf()))
                .andExpect(status().isForbidden());

        // User B danh dau da doc thong bao cua minh thanh cong
        mockMvc.perform(post("/notifications/" + notifB.getId() + "/read")
                        .with(user(toPrincipal(userB))).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/notifications?filter=all"));

        Notification updated = notificationRepository.findById(notifB.getId()).orElseThrow();
        assertThat(updated.isRead()).isTrue();
    }

    @Test
    @DisplayName("Phát BookingApprovedEvent tự động tạo thông báo cho mọi thành viên nhóm và hiển thị trên /notifications")
    void observerIntegration_bookingApprovedCreatesNotifications() throws Exception {
        User leader = createUser("obs.leader@studymate.test", "Leader");
        User member = createUser("obs.member@studymate.test", "Member");

        StudyGroup group = new StudyGroup();
        group.setName("Nhóm Observer");
        group.setSubjectCode("INT2204");
        group.setSubjectName("OOP");
        group.setMaxMembers(5);
        group.setLeaderId(leader.getId());
        group.setCreatedAt(LocalDateTime.now());
        group.setUpdatedAt(LocalDateTime.now());
        group = studyGroupRepository.save(group);

        addMember(group, leader.getId());
        addMember(group, member.getId());

        LocalDateTime start = LocalDateTime.of(2026, 12, 5, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 5, 10, 0);
        eventPublisher.publishEvent(new BookingApprovedEvent(100L, 1L, "P201", group.getId(), leader.getId(), 99L, start, end));

        assertThat(notificationRepository.countByUserIdAndReadFalse(leader.getId())).isEqualTo(1);
        assertThat(notificationRepository.countByUserIdAndReadFalse(member.getId())).isEqualTo(1);

        mockMvc.perform(get("/notifications").with(user(toPrincipal(member))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("P201")));
    }

    private void addMember(StudyGroup group, Long userId) {
        GroupMember gm = new GroupMember();
        gm.setGroup(group);
        gm.setUserId(userId);
        gm.setJoinedAt(LocalDateTime.now());
        groupMemberRepository.save(gm);
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("pass12345"));
        u.setFullName(fullName);
        u.setRole(Role.STUDENT);
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        return userRepository.save(u);
    }

    private CurrentUser toPrincipal(User user) {
        return new CurrentUser(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getFullName(),
                user.getRole(),
                user.isEnabled(),
                true,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }
}
