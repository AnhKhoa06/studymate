package com.studymate.insight;

import com.studymate.common.security.CurrentUser;
import com.studymate.insight.dto.WeeklyScheduleDto;
import com.studymate.insight.service.WeeklyScheduleService;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = "insight.scheduling.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InsightScheduleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WeeklyScheduleService weeklyScheduleService;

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
        SecurityContextHolder.clearContext();
        cleanTestTables();
    }

    private void cleanTestTables() {
        jdbcTemplate.update("DELETE FROM bookings");
        jdbcTemplate.update("DELETE FROM group_members");
        jdbcTemplate.update("DELETE FROM study_groups");
        jdbcTemplate.update("DELETE FROM rooms");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Chưa đăng nhập vào /insight bị chuyển hướng tới /login")
    void insight_unauthenticated_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/insight"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("MANAGER và ADMIN truy cập /insight bị từ chối 403")
    void insight_nonStudentRole_returns403() throws Exception {
        User manager = createUserWithRole("manager.sched@studymate.test", "Quản Lý", Role.MANAGER);
        User admin = createUserWithRole("admin.sched@studymate.test", "Quản Trị", Role.ADMIN);

        mockMvc.perform(get("/insight").with(user(toPrincipal(manager))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/insight").with(user(toPrincipal(admin))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Sinh viên chỉ thấy lịch đặt phòng trong tuần của nhóm mình tham gia")
    void insight_authenticatedStudent_seesOnlyOwnGroupWeeklySchedule() throws Exception {
        User studentA = createUser("studentA.sched@studymate.test", "Sinh Vien A");
        User studentB = createUser("studentB.sched@studymate.test", "Sinh Vien B");

        long groupA = insertGroup("Nhóm Java A", "INT2204", studentA.getId());
        insertMember(groupA, studentA.getId());

        long groupB = insertGroup("Nhóm Bảo Mật B", "INT3301", studentB.getId());
        insertMember(groupB, studentB.getId());

        long roomA = insertRoom("A2-101", "A2");
        long roomB = insertRoom("B2-205", "B2");

        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        // Lich trong tuan hien tai cua nhom A (APPROVED + CHECKED_IN + NO_SHOW) va nhom B
        insertBooking(roomA, groupA, studentA.getId(), monday.plusDays(1).atTime(14, 0), monday.plusDays(1).atTime(16, 0), "APPROVED");
        insertBooking(roomA, groupA, studentA.getId(), monday.plusDays(2).atTime(10, 0), monday.plusDays(2).atTime(12, 0), "CHECKED_IN");
        insertBooking(roomA, groupA, studentA.getId(), monday.plusDays(3).atTime(15, 0), monday.plusDays(3).atTime(17, 0), "NO_SHOW");
        insertBooking(roomB, groupB, studentB.getId(), monday.plusDays(1).atTime(9, 0), monday.plusDays(1).atTime(11, 0), "APPROVED");
        // Lich tuan sau cua nhom A
        insertBooking(roomA, groupA, studentA.getId(), monday.plusWeeks(1).atTime(8, 0), monday.plusWeeks(1).atTime(10, 0), "APPROVED");

        mockMvc.perform(get("/insight").with(user(toPrincipal(studentA))))
                .andExpect(status().isOk())
                .andExpect(view().name("insight/index"))
                .andExpect(content().string(containsString("A2-101")))
                .andExpect(content().string(containsString("Nhóm Java A")))
                .andExpect(content().string(containsString("Đã check-in")))
                .andExpect(content().string(not(containsString("B2-205"))))
                .andExpect(content().string(not(containsString("Nhóm Bảo Mật B"))));

        // Lich mini bao gom ca CHECKED_IN va NO_SHOW, con lich tuan chinh chi gom buoi hop le (APPROVED + CHECKED_IN)
        CurrentUser principal = toPrincipal(studentA);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        WeeklyScheduleDto regularSchedule = weeklyScheduleService.getWeeklySchedule(studentA.getId(), monday);
        WeeklyScheduleDto miniSchedule = weeklyScheduleService.getMiniWeeklySchedule(studentA.getId(), monday);
        assertThat(regularSchedule.totalSessions()).isEqualTo(2);
        assertThat(miniSchedule.totalSessions()).isEqualTo(3);

        // Chuyen sang tuan sau bang tham so week
        mockMvc.perform(get("/insight")
                        .param("week", monday.plusWeeks(1).toString())
                        .with(user(toPrincipal(studentA))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("08:00 - 10:00")))
                .andExpect(content().string(containsString("A2-101")));
    }

    private User createUser(String email, String fullName) {
        return createUserWithRole(email, fullName, Role.STUDENT);
    }

    private User createUserWithRole(String email, String fullName, Role role) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setFullName(fullName);
        user.setRole(role);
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

    private long insertGroup(String name, String subjectCode, long leaderId) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO study_groups (name, subject_code, subject_name, max_members, description, leader_id, created_at, updated_at)
                    VALUES (?, ?, 'Lập trình hướng đối tượng', 6, '', ?, ?, ?)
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
                VALUES (?, ?, ?, ?, ?, 'Học nhóm', ?, 0, ?, ?)
                """,
                roomId, groupId, userId, Timestamp.valueOf(start), Timestamp.valueOf(end), status,
                Timestamp.valueOf(now), Timestamp.valueOf(now)
        );
    }
}
