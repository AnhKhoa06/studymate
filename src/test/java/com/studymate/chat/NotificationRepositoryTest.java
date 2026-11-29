package com.studymate.chat;

import com.studymate.chat.entity.Notification;
import com.studymate.chat.entity.NotificationType;
import com.studymate.chat.repository.NotificationRepository;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class NotificationRepositoryTest {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    private User user1;
    private User user2;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        userRepository.deleteAll();

        user1 = createUser("notif1@studymate.test");
        user2 = createUser("notif2@studymate.test");

        saveNotification(user1.getId(), NotificationType.INVITATION_SENT, "Thong bao 1", false);
        saveNotification(user1.getId(), NotificationType.BOOKING_APPROVED, "Thong bao 2", true);
        saveNotification(user1.getId(), NotificationType.MEMBER_LEFT, "Thong bao 3", false);
        saveNotification(user2.getId(), NotificationType.INVITATION_SENT, "Thong bao user 2", false);
    }

    @Test
    @DisplayName("findByUserIdOrderByCreatedAtDesc va loc chua doc tra dung ket qua")
    void findAndFilterNotifications_correctResults() {
        Page<Notification> all = notificationRepository.findByUserIdOrderByCreatedAtDesc(
                user1.getId(), PageRequest.of(0, 10));
        Page<Notification> unread = notificationRepository.findByUserIdAndReadOrderByCreatedAtDesc(
                user1.getId(), false, PageRequest.of(0, 10));

        assertThat(all.getTotalElements()).isEqualTo(3);
        assertThat(unread.getTotalElements()).isEqualTo(2);
        assertThat(notificationRepository.countByUserIdAndReadFalse(user1.getId())).isEqualTo(2);
    }

    @Test
    @DisplayName("markAllAsReadByUserId chi danh dau thong bao cua dung user")
    void markAllAsReadByUserId_onlyUpdatesTargetUser() {
        int updated = notificationRepository.markAllAsReadByUserId(user1.getId());

        assertThat(updated).isEqualTo(2);
        assertThat(notificationRepository.countByUserIdAndReadFalse(user1.getId())).isZero();
        assertThat(notificationRepository.countByUserIdAndReadFalse(user2.getId())).isEqualTo(1);
    }

    private User createUser(String email) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setFullName("Test User");
        u.setRole(Role.STUDENT);
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        return userRepository.save(u);
    }

    private void saveNotification(Long userId, NotificationType type, String title, boolean read) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setBody("Noi dung " + title);
        n.setLink("/groups");
        n.setRead(read);
        n.setCreatedAt(LocalDateTime.now());
        notificationRepository.save(n);
    }
}
