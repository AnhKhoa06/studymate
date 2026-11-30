package com.studymate.insight;

import com.studymate.common.security.CurrentUser;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = "insight.scheduling.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InsightSuggestionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanBefore() {
        cleanTestTables();
    }

    @AfterEach
    void cleanAfter() {
        cleanTestTables();
    }

    private void cleanTestTables() {
        jdbcTemplate.update("DELETE FROM bookings");
        jdbcTemplate.update("DELETE FROM group_members");
        jdbcTemplate.update("DELETE FROM study_groups");
        jdbcTemplate.update("DELETE FROM rooms");
        jdbcTemplate.update("DELETE FROM availability_slots");
        jdbcTemplate.update("DELETE FROM student_profiles");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Sinh viên ngoài nhóm truy cập gợi ý phòng cho nhóm khác bị từ chối 403")
    void suggestRooms_nonMember_returns403() throws Exception {
        User outsider = createUser("outsider.sug@studymate.test", "Người Ngoài");
        User leader = createUser("leader.sug@studymate.test", "Trưởng Nhóm");

        long otherGroupId = insertGroup("Nhóm Riêng", "INT2204", leader.getId());
        insertMember(otherGroupId, leader.getId());

        mockMvc.perform(get("/insight")
                        .param("suggest", "1")
                        .param("groupId", String.valueOf(otherGroupId))
                        .param("date", LocalDate.now().plusDays(1).toString())
                        .with(user(toPrincipal(outsider))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Thành viên nhóm nhận được top phòng trống phù hợp theo giờ rảnh chung và bỏ qua phòng đã bận")
    void suggestRooms_memberGetsRankedAvailableRoomsWithReasons() throws Exception {
        User student1 = createUser("sv1.sug@studymate.test", "Sinh Viên 1");
        User student2 = createUser("sv2.sug@studymate.test", "Sinh Viên 2");
        User otherStudent = createUser("other.sug@studymate.test", "Sinh Viên Khác");

        long groupId = insertGroup("Nhóm CNPM", "INT2208", student1.getId());
        insertMember(groupId, student1.getId());
        insertMember(groupId, student2.getId());

        long otherGroupId = insertGroup("Nhóm Khác", "INT2209", otherStudent.getId());
        insertMember(otherGroupId, otherStudent.getId());

        LocalDate targetDate = LocalDate.now().plusDays(2);
        int dayOfWeek = targetDate.getDayOfWeek().getValue();

        long profile1 = insertProfile(student1.getId());
        long profile2 = insertProfile(student2.getId());
        insertAvailability(profile1, dayOfWeek, LocalTime.of(13, 30), LocalTime.of(17, 0));
        insertAvailability(profile2, dayOfWeek, LocalTime.of(14, 0), LocalTime.of(16, 0));

        long busyRoom = insertRoom("F1-101", "F1", 4, "Máy chiếu, Bảng trắng");
        insertRoom("F1-102", "F1", 4, "Máy chiếu, Bảng trắng");
        insertRoom("F1-103", "F1", 30, "Bảng trắng");

        // F1-101 da co lich duyet cua nhom khac trung khung 14:00 - 16:00 -> phai bi loai khoi goi y
        insertBooking(busyRoom, otherGroupId, otherStudent.getId(), targetDate.atTime(14, 0), targetDate.atTime(16, 0), "APPROVED");

        mockMvc.perform(get("/insight")
                        .param("suggest", "1")
                        .param("groupId", String.valueOf(groupId))
                        .param("date", targetDate.toString())
                        .param("requiredEquipment", "Máy chiếu")
                        .with(user(toPrincipal(student1))))
                .andExpect(status().isOk())
                .andExpect(view().name("insight/index"))
                .andExpect(content().string(containsString("F1-102")))
                .andExpect(content().string(containsString("Khớp giờ rảnh chung 14:00 - 16:00 (2/2 thành viên)")))
                .andExpect(content().string(containsString("Đáp ứng thiết bị: Máy chiếu")))
                .andExpect(content().string(not(containsString("Phòng F1-101"))));
    }

    private User createUser(String email, String fullName) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setFullName(fullName);
        user.setRole(Role.STUDENT);
        user.setEnabled(true);
        user.setCreatedAt(LocalDateTime.now());
        return userRepository.save(user);
    }

    private CurrentUser toPrincipal(User user) {
        return new CurrentUser(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getFullName(),
                user.getRole(),
                user.isEnabled(),
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }

    private long insertProfile(long userId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO student_profiles (user_id, updated_at) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setLong(1, userId);
            ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertAvailability(long profileId, int dayOfWeek, LocalTime start, LocalTime end) {
        jdbcTemplate.update(
                "INSERT INTO availability_slots (profile_id, day_of_week, start_time, end_time) VALUES (?, ?, ?, ?)",
                profileId, dayOfWeek, Time.valueOf(start), Time.valueOf(end)
        );
    }

    private long insertGroup(String name, String subjectCode, long leaderId) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO study_groups (name, subject_code, subject_name, max_members, description, leader_id, created_at, updated_at)
                    VALUES (?, ?, 'Công nghệ phần mềm', 6, '', ?, ?, ?)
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

    private long insertRoom(String code, String building, int capacity, String equipment) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO rooms (code, building, capacity, equipment, status, version, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'AVAILABLE', 0, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, code);
            ps.setString(2, building);
            ps.setInt(3, capacity);
            ps.setString(4, equipment);
            ps.setTimestamp(5, Timestamp.valueOf(now));
            ps.setTimestamp(6, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertBooking(long roomId, long groupId, long userId, LocalDateTime start, LocalDateTime end, String status) {
        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update(
                """
                INSERT INTO bookings (room_id, group_id, requested_by_user_id, start_time, end_time, purpose, status, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'Học nhóm', ?, 0, ?, ?)
                """,
                roomId, groupId, userId, Timestamp.valueOf(start), Timestamp.valueOf(end), status,
                Timestamp.valueOf(now), Timestamp.valueOf(now)
        );
    }
}
