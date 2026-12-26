package com.studymate.room;

import com.studymate.common.security.CurrentUser;
import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.IssueCategory;
import com.studymate.room.entity.IssueStatus;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomIssueReport;
import com.studymate.room.entity.RoomStatus;
import com.studymate.room.repository.BookingRepository;
import com.studymate.room.repository.BookingReputationRepository;
import com.studymate.room.repository.ReputationLogRepository;
import com.studymate.room.repository.RoomIssueReportRepository;
import com.studymate.room.repository.RoomRepository;
import com.studymate.room.service.GroupLeaderChecker;
import com.studymate.room.service.GroupMembershipChecker;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoomCheckInAndIssueWebIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingReputationRepository reputationRepository;

    @Autowired
    private ReputationLogRepository reputationLogRepository;

    @Autowired
    private RoomIssueReportRepository issueReportRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private GroupLeaderChecker groupLeaderChecker;

    @MockitoBean
    private GroupMembershipChecker groupMembershipChecker;

    @AfterEach
    void tearDown() {
        issueReportRepository.deleteAll();
        reputationLogRepository.deleteAll();
        reputationRepository.deleteAll();
        bookingRepository.deleteAll();
        roomRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("MockMvc: sinh viên check-in, trả phòng, báo cáo sự cố; người ngoài bị 403; thiếu CSRF bị 403")
    void studentCheckInCompleteAndReportIssueFlow() throws Exception {
        User leader = createUser("leader.webci@studymate.test", Role.STUDENT);
        User member = createUser("member.webci@studymate.test", Role.STUDENT);
        User outsider = createUser("outsider.webci@studymate.test", Role.STUDENT);
        Room room = createRoom("B1-701");

        when(groupLeaderChecker.isGroupLeader(leader.getId(), 701L)).thenReturn(true);
        when(groupMembershipChecker.isGroupMember(member.getId(), 701L)).thenReturn(true);
        when(groupMembershipChecker.isGroupMember(outsider.getId(), 701L)).thenReturn(false);

        LocalDateTime now = LocalDateTime.now();
        Booking booking = createBooking(room, 701L, leader.getId(), now.plusMinutes(2), now.plusHours(2),
                BookingStatus.APPROVED, "K9M4PQ");

        // Thieu CSRF -> 403
        mockMvc.perform(post("/bookings/" + booking.getId() + "/check-in")
                        .with(user(toPrincipal(member)))
                        .param("code", "K9M4PQ"))
                .andExpect(status().isForbidden());

        // Nguoi ngoai nhom -> 403
        mockMvc.perform(post("/bookings/" + booking.getId() + "/check-in")
                        .with(user(toPrincipal(outsider)))
                        .with(csrf())
                        .param("code", "K9M4PQ"))
                .andExpect(status().isForbidden());

        // Chua check-in ma bam Tra phong -> thong bao loi, trang thai van APPROVED
        mockMvc.perform(post("/bookings/" + booking.getId() + "/complete")
                        .with(user(toPrincipal(leader)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/bookings"))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.APPROVED);

        // Thanh vien nhom check-in dung ma -> CHECKED_IN
        mockMvc.perform(post("/bookings/" + booking.getId() + "/check-in")
                        .with(user(toPrincipal(member)))
                        .with(csrf())
                        .param("code", "k9m4pq"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/bookings"))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CHECKED_IN);

        // Bao cao su co sau check-in (nguoi ngoai bi 403)
        mockMvc.perform(post("/bookings/" + booking.getId() + "/issues")
                        .with(user(toPrincipal(outsider)))
                        .with(csrf())
                        .param("category", IssueCategory.PROJECTOR.name())
                        .param("description", "Máy chiếu mờ"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/bookings/" + booking.getId() + "/issues")
                        .with(user(toPrincipal(member)))
                        .with(csrf())
                        .param("category", IssueCategory.PROJECTOR.name())
                        .param("description", "Máy chiếu không lên hình"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/bookings"))
                .andExpect(flash().attributeExists("successMessage"));

        List<RoomIssueReport> reports = issueReportRepository.findAll();
        assertThat(reports).hasSize(1);
        assertThat(reports.get(0).getStatus()).isEqualTo(IssueStatus.OPEN);

        // Tra phong -> COMPLETED
        mockMvc.perform(post("/bookings/" + booking.getId() + "/complete")
                        .with(user(toPrincipal(member)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/bookings"))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.COMPLETED);
    }

    @Test
    @DisplayName("MockMvc: MANAGER xem điểm uy tín, check-in tại quầy, xử lý sự cố và pre-fill khóa phòng; STUDENT bị 403")
    void managerCheckInAtDeskAndResolveIssues() throws Exception {
        User student = createUser("student.mgri@studymate.test", Role.STUDENT);
        User manager = createUser("manager.mgri@studymate.test", Role.MANAGER);
        Room room = createRoom("B1-702");

        LocalDateTime now = LocalDateTime.now();
        Booking approved = createBooking(room, 702L, student.getId(), now.plusMinutes(5), now.plusHours(2),
                BookingStatus.APPROVED, "W7X8YZ");

        RoomIssueReport issue = new RoomIssueReport();
        issue.setRoom(room);
        issue.setBookingId(approved.getId());
        issue.setReportedByUserId(student.getId());
        issue.setCategory(IssueCategory.AIR_CONDITIONER);
        issue.setDescription("Điều hòa không mát");
        issue.setStatus(IssueStatus.OPEN);
        issue.setCreatedAt(now);
        issue = issueReportRepository.save(issue);

        // STUDENT bi 403 o cac endpoint manager moi
        mockMvc.perform(post("/manager/bookings/" + approved.getId() + "/check-in")
                        .with(user(toPrincipal(student)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/manager/rooms/issues/" + issue.getId() + "/resolve")
                        .with(user(toPrincipal(student)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // MANAGER thay diem uy tin va nut Check-in tai quay
        mockMvc.perform(get("/manager/bookings")
                        .param("status", "APPROVED")
                        .with(user(toPrincipal(manager))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Uy tín: 100/100")))
                .andExpect(content().string(containsString("Check-in tại quầy")));

        // MANAGER xac nhan check-in tai quay
        mockMvc.perform(post("/manager/bookings/" + approved.getId() + "/check-in")
                        .with(user(toPrincipal(manager)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manager/bookings"))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(bookingRepository.findById(approved.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CHECKED_IN);

        // MANAGER xem su co o /manager/rooms va link pre-fill o /manager/room-blocks
        mockMvc.perform(get("/manager/rooms").with(user(toPrincipal(manager))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Điều hòa không mát")));

        MvcResult blockFormResult = mockMvc.perform(get("/manager/room-blocks")
                        .param("roomId", room.getId().toString())
                        .param("reason", "Bảo trì điều hòa")
                        .with(user(toPrincipal(manager))))
                .andExpect(status().isOk())
                .andReturn();
        String blockHtml = HtmlUtils.htmlUnescape(blockFormResult.getResponse().getContentAsString());
        assertThat(blockHtml).contains("value=\"Bảo trì điều hòa\"");
        assertThat(blockHtml).contains("value=\"" + room.getId() + "\" selected=\"selected\"");

        // MANAGER danh dau da xu ly su co
        mockMvc.perform(post("/manager/rooms/issues/" + issue.getId() + "/resolve")
                        .with(user(toPrincipal(manager)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manager/rooms"))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(issueReportRepository.findById(issue.getId()).orElseThrow().getStatus())
                .isEqualTo(IssueStatus.RESOLVED);
    }

    private User createUser(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Secret123!"));
        u.setFullName("Test User");
        u.setRole(role);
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
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }

    private Room createRoom(String code) {
        LocalDateTime now = LocalDateTime.now();
        Room r = new Room();
        r.setCode(code);
        r.setBuilding("B1");
        r.setCapacity(12);
        r.setEquipment("Máy chiếu, Điều hòa");
        r.setStatus(RoomStatus.AVAILABLE);
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        return roomRepository.save(r);
    }

    private Booking createBooking(Room room,
                                  Long groupId,
                                  Long userId,
                                  LocalDateTime start,
                                  LocalDateTime end,
                                  BookingStatus status,
                                  String checkInCode) {
        LocalDateTime now = LocalDateTime.now();
        Booking b = new Booking();
        b.setRoom(room);
        b.setGroupId(groupId);
        b.setRequestedByUserId(userId);
        b.setStartTime(start);
        b.setEndTime(end);
        b.setPurpose("Học nhóm");
        b.setStatus(status);
        b.setCheckInCode(checkInCode);
        b.setCreatedAt(now);
        b.setUpdatedAt(now);
        return bookingRepository.save(b);
    }
}
