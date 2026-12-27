package com.studymate.insight;

import com.studymate.common.security.CurrentUser;
import com.studymate.insight.dto.ManagerDashboardDto;
import com.studymate.insight.service.DashboardService;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ManagerDashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DashboardService dashboardService;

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
        jdbcTemplate.update("DELETE FROM rooms");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Chưa đăng nhập vào /manager/dashboard bị chuyển hướng tới /login")
    void dashboard_unauthenticated_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/manager/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("STUDENT và ADMIN truy cập /manager/dashboard bị từ chối 403")
    void dashboard_nonManagerRole_returns403() throws Exception {
        User student = createUser("student.dash@studymate.test", "Sinh Vien", Role.STUDENT);
        User admin = createUser("admin.dash@studymate.test", "Quan Tri", Role.ADMIN);

        mockMvc.perform(get("/manager/dashboard").with(user(toPrincipal(student))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/manager/dashboard").with(user(toPrincipal(admin))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("DashboardService chặn STUDENT gọi trực tiếp bằng @PreAuthorize")
    void dashboardService_studentRole_throwsAccessDenied() {
        User student = createUser("student.svc@studymate.test", "Sinh Vien", Role.STUDENT);
        CurrentUser principal = toPrincipal(student);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );

        assertThatThrownBy(() -> dashboardService.getManagerDashboard(7))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("MANAGER xem /manager/dashboard trả 200 với đúng số liệu tổng hợp")
    void dashboard_manager_displaysAggregatedMetrics() throws Exception {
        User manager = createUser("manager.dash@studymate.test", "Quan Ly", Role.MANAGER);
        User student = createUser("requester.dash@studymate.test", "Nguoi Dat", Role.STUDENT);

        long roomA = insertRoom("C1-101", "C1", 10, "AVAILABLE");
        long roomB = insertRoom("C1-102", "C1", 8, "AVAILABLE");
        insertRoom("C1-103", "C1", 12, "MAINTENANCE");

        LocalDate today = LocalDate.now();
        // 3 luot hop le luc 14:00 (APPROVED, CHECKED_IN, COMPLETED -> gio cao diem) va 1 luot PENDING luc 09:00
        insertBooking(roomA, student.getId(), today.atTime(14, 0), today.atTime(16, 0), "APPROVED");
        insertBooking(roomA, student.getId(), today.minusDays(3).atTime(14, 0), today.minusDays(3).atTime(16, 0), "CHECKED_IN");
        insertBooking(roomA, student.getId(), today.minusDays(1).atTime(14, 0), today.minusDays(1).atTime(16, 0), "COMPLETED");
        insertBooking(roomA, student.getId(), today.atTime(9, 0), today.atTime(11, 0), "PENDING");
        // 1 luot NO_SHOW va 1 luot CANCELLED cho phong C1-101, phong C1-102 khong co luot nao (it dung nhat)
        insertBooking(roomA, student.getId(), today.minusDays(2).atTime(10, 0), today.minusDays(2).atTime(12, 0), "NO_SHOW");
        insertBooking(roomA, student.getId(), today.minusDays(2).atTime(15, 0), today.minusDays(2).atTime(17, 0), "CANCELLED");

        MvcResult result = mockMvc.perform(get("/manager/dashboard")
                        .param("days", "7")
                        .with(user(toPrincipal(manager))))
                .andExpect(status().isOk())
                .andExpect(view().name("manager/dashboard"))
                .andExpect(model().attributeExists("dashboard"))
                .andExpect(content().string(containsString("Tổng quan hiệu suất sử dụng phòng")))
                .andExpect(content().string(containsString("Check-in: 1")))
                .andExpect(content().string(containsString("Vắng mặt (NO_SHOW): 1")))
                .andExpect(content().string(containsString("C1-102")))
                .andExpect(content().string(containsString("C1-101")))
                .andReturn();

        ManagerDashboardDto dto = (ManagerDashboardDto) result.getModelAndView().getModel().get("dashboard");
        assertThat(dto.summary().totalRooms()).isEqualTo(3);
        assertThat(dto.summary().totalAvailableRooms()).isEqualTo(2);
        assertThat(dto.summary().totalBookings()).isEqualTo(6);
        assertThat(dto.summary().approvedBookings()).isEqualTo(1);
        assertThat(dto.summary().checkedInBookings()).isEqualTo(1);
        assertThat(dto.summary().completedBookings()).isEqualTo(1);
        assertThat(dto.summary().pendingBookings()).isEqualTo(1);
        assertThat(dto.summary().noShowBookings()).isEqualTo(1);
        assertThat(dto.summary().cancelledBookings()).isEqualTo(1);
        // 3 luot (APPROVED + CHECKED_IN + COMPLETED) * 120 phut = 360 phut / (2 phong * 7 ngay * 720 phut) = 3.6%
        assertThat(dto.summary().occupancyRatePercent()).isEqualTo(3.6);

        assertThat(dto.topPeakHour()).isNotNull();
        assertThat(dto.topPeakHour().hour()).isEqualTo(14);
        assertThat(dto.topPeakHour().bookingCount()).isEqualTo(3);

        assertThat(dto.leastUsedRooms()).hasSize(2);
        assertThat(dto.leastUsedRooms().get(0).roomCode()).isEqualTo("C1-102");
        assertThat(dto.leastUsedRooms().get(0).bookingCount()).isZero();
        assertThat(dto.leastUsedRooms().get(1).roomCode()).isEqualTo("C1-101");
        assertThat(dto.leastUsedRooms().get(1).bookingCount()).isEqualTo(4);

        assertThat(dto.abandonedRooms()).hasSize(1);
        assertThat(dto.abandonedRooms().get(0).roomCode()).isEqualTo("C1-101");
        assertThat(dto.abandonedRooms().get(0).abandonedCount()).isEqualTo(2);
        assertThat(roomB).isPositive();
    }

    private User createUser(String email, String fullName, Role role) {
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

    private long insertRoom(String code, String building, int capacity, String status) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO rooms (code, building, capacity, equipment, status, version, created_at, updated_at)
                    VALUES (?, ?, ?, '', ?, 0, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, code);
            ps.setString(2, building);
            ps.setInt(3, capacity);
            ps.setString(4, status);
            ps.setTimestamp(5, Timestamp.valueOf(now));
            ps.setTimestamp(6, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertBooking(long roomId, long userId, LocalDateTime start, LocalDateTime end, String status) {
        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update(
                """
                INSERT INTO bookings (room_id, group_id, requested_by_user_id, start_time, end_time, purpose, status, version, created_at, updated_at)
                VALUES (?, 1, ?, ?, ?, 'Học nhóm', ?, 0, ?, ?)
                """,
                roomId,
                userId,
                Timestamp.valueOf(start),
                Timestamp.valueOf(end),
                status,
                Timestamp.valueOf(now),
                Timestamp.valueOf(now)
        );
    }
}
