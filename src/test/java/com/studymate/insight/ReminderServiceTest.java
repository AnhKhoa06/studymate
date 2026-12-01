package com.studymate.insight;

import com.studymate.insight.entity.ReminderStatus;
import com.studymate.insight.repository.ReminderLogRepository;
import com.studymate.insight.service.ReminderService;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = "insight.scheduling.enabled=false")
@ActiveProfiles("test")
class ReminderServiceTest {

    @Autowired
    private ReminderService reminderService;

    @Autowired
    private ReminderLogRepository reminderLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private JavaMailSender mailSender;

    @BeforeEach
    void cleanBefore() {
        cleanTestTables();
    }

    @AfterEach
    void cleanAfter() {
        cleanTestTables();
    }

    private void cleanTestTables() {
        reminderLogRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM bookings");
        jdbcTemplate.update("DELETE FROM group_members");
        jdbcTemplate.update("DELETE FROM study_groups");
        jdbcTemplate.update("DELETE FROM rooms");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Gửi email nhắc cho các thành viên trước giờ học và không gửi trùng khi chạy lại")
    void sendUpcomingBookingReminders_sendsOnceAndPreventsDuplicates() {
        User leader = createUser("leader.rem@studymate.test", "Trưởng Nhóm", true);
        User member = createUser("member.rem@studymate.test", "Thành Viên", true);
        User disabledMember = createUser("locked.rem@studymate.test", "Bị Khóa", false);

        long groupId = insertGroup("Nhóm CTDL", "INT2210", leader.getId());
        insertMember(groupId, leader.getId());
        insertMember(groupId, member.getId());
        insertMember(groupId, disabledMember.getId());

        long roomId = insertRoom("D1-202", "D1");
        LocalDateTime now = LocalDateTime.of(2026, 12, 20, 13, 30);

        // Booking APPROVED sap bat dau sau 30 phut -> duoc nhac
        insertBooking(roomId, groupId, leader.getId(), now.plusMinutes(30), now.plusMinutes(150), "APPROVED");
        // Booking PENDING trong khung 60 phut -> KHONG nhac
        insertBooking(roomId, groupId, leader.getId(), now.plusMinutes(40), now.plusMinutes(160), "PENDING");
        // Booking APPROVED bat dau sau 4 gio -> KHONG nhac
        insertBooking(roomId, groupId, leader.getId(), now.plusHours(4), now.plusHours(6), "APPROVED");

        int firstRunCount = reminderService.sendUpcomingBookingReminders(now);
        int secondRunCount = reminderService.sendUpcomingBookingReminders(now.plusMinutes(5));

        assertThat(firstRunCount).isEqualTo(2);
        assertThat(secondRunCount).isZero();

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(captor.capture());

        List<String> sentRecipients = captor.getAllValues().stream()
                .map(msg -> msg.getTo()[0])
                .toList();
        assertThat(sentRecipients).containsExactlyInAnyOrder("leader.rem@studymate.test", "member.rem@studymate.test");
        assertThat(captor.getAllValues().get(0).getSubject()).contains("D1-202");

        assertThat(reminderLogRepository.findAll())
                .hasSize(2)
                .allMatch(log -> log.getStatus() == ReminderStatus.SENT);

        // Dam bao test verify dung so lan goi
        verify(mailSender, times(2)).send(any(SimpleMailMessage.class));
    }

    private User createUser(String email, String fullName, boolean enabled) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setFullName(fullName);
        user.setRole(Role.STUDENT);
        user.setEnabled(enabled);
        user.setCreatedAt(LocalDateTime.now());
        return userRepository.save(user);
    }

    private long insertGroup(String name, String subjectCode, long leaderId) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO study_groups (name, subject_code, subject_name, max_members, description, leader_id, created_at, updated_at)
                    VALUES (?, ?, 'Cấu trúc dữ liệu', 6, '', ?, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, name);
            ps.setString(2, subjectCode);
            ps.setLong(3, leaderId);
            ps.setTimestamp(4, Timestamp.valueOf(now));
            ps.setTimestamp(5, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertMember(long groupId, long userId) {
        jdbcTemplate.update(
                "INSERT INTO group_members (group_id, user_id, joined_at) VALUES (?, ?, ?)",
                groupId, userId, Timestamp.valueOf(LocalDateTime.now())
        );
    }

    private long insertRoom(String code, String building) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO rooms (code, building, capacity, equipment, status, version, created_at, updated_at)
                    VALUES (?, ?, 10, 'Bảng trắng', 'AVAILABLE', 0, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, code);
            ps.setString(2, building);
            ps.setTimestamp(3, Timestamp.valueOf(now));
            ps.setTimestamp(4, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertBooking(long roomId, long groupId, long userId, LocalDateTime start, LocalDateTime end, String status) {
        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update(
                """
                INSERT INTO bookings (room_id, group_id, requested_by_user_id, start_time, end_time, purpose, status, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'Ôn tập cuối kỳ', ?, 0, ?, ?)
                """,
                roomId, groupId, userId, Timestamp.valueOf(start), Timestamp.valueOf(end), status,
                Timestamp.valueOf(now), Timestamp.valueOf(now)
        );
    }
}
