package com.studymate.room;

import com.studymate.common.security.CurrentUser;
import com.studymate.room.dto.BookingCreateRequest;
import com.studymate.room.dto.BookingDto;
import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomStatus;
import com.studymate.room.event.BookingNoShowEvent;
import com.studymate.room.repository.BookingRepository;
import com.studymate.room.repository.BookingReputationRepository;
import com.studymate.room.repository.ReputationLogRepository;
import com.studymate.room.repository.RoomIssueReportRepository;
import com.studymate.room.repository.RoomRepository;
import com.studymate.room.service.BookingService;
import com.studymate.room.service.GroupLeaderChecker;
import com.studymate.room.service.GroupMembershipChecker;
import com.studymate.room.service.ReputationService;
import com.studymate.room.state.InvalidBookingStateException;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@SpringBootTest
@RecordApplicationEvents
@ActiveProfiles("test")
class RoomCheckInNoShowReputationTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReputationService reputationService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingReputationRepository reputationRepository;

    @Autowired
    private ReputationLogRepository reputationLogRepository;

    @Autowired
    private RoomIssueReportRepository issueReportRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ApplicationEvents applicationEvents;

    @MockitoBean
    private GroupLeaderChecker groupLeaderChecker;

    @MockitoBean
    private GroupMembershipChecker groupMembershipChecker;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        issueReportRepository.deleteAll();
        reputationLogRepository.deleteAll();
        reputationRepository.deleteAll();
        bookingRepository.deleteAll();
        roomRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Check-in bằng mã 6 số bởi thành viên nhóm, sai mã/ngoài giờ bị chặn, trả phòng đúng hẹn +2 điểm")
    void checkInAndCompleteOnTime_updatesStatusAndReputation() {
        User leader = createUser("leader.ci@studymate.test", Role.STUDENT);
        User member = createUser("member.ci@studymate.test", Role.STUDENT);
        User outsider = createUser("outsider.ci@studymate.test", Role.STUDENT);
        User manager = createUser("manager.ci@studymate.test", Role.MANAGER);
        Room room = createRoom("B1-601");

        // Ha diem uy tin truoc de kiem tra +2 khi tra phong dung hen
        reputationService.adjustScore(leader.getId(), null, -10, "Kiểm thử điểm nền");
        assertThat(reputationService.getScore(leader.getId())).isEqualTo(90);

        when(groupLeaderChecker.isGroupLeader(leader.getId(), 601L)).thenReturn(true);
        when(groupMembershipChecker.isGroupMember(member.getId(), 601L)).thenReturn(true);
        when(groupMembershipChecker.isGroupMember(outsider.getId(), 601L)).thenReturn(false);

        // Tao don trong tuong lai gan (5 phut nua bat dau -> nam trong khung check-in [-10p, +15p])
        LocalDateTime start = LocalDateTime.now().plusMinutes(5);
        LocalDateTime end = start.plusHours(2);

        setContext(leader);
        BookingDto pending = bookingService.createBooking(leader.getId(), buildRequest(room.getId(), 601L, start, end));

        setContext(manager);
        BookingDto approved = bookingService.approveBooking(pending.id(), manager.getId());
        assertThat(approved.checkInCode()).hasSize(6);

        // Nguoi ngoai nhom -> 403
        setContext(outsider);
        assertThatThrownBy(() -> bookingService.checkInByStudent(approved.id(), outsider.getId(), approved.checkInCode()))
                .isInstanceOf(AccessDeniedException.class);

        // Thanh vien nhom nhap sai ma -> IllegalArgumentException
        setContext(member);
        assertThatThrownBy(() -> bookingService.checkInByStudent(approved.id(), member.getId(), "WRONG1"))
                .isInstanceOf(IllegalArgumentException.class);

        // Thanh vien nhom nhap dung ma (khong phan biet hoa thuong) -> CHECKED_IN
        BookingDto checkedIn = bookingService.checkInByStudent(
                approved.id(), member.getId(), approved.checkInCode().toLowerCase());
        assertThat(checkedIn.status()).isEqualTo(BookingStatus.CHECKED_IN);
        assertThat(checkedIn.checkedInByUserId()).isEqualTo(member.getId());

        // Tra phong dung hen -> COMPLETED va +2 diem uy tin cho nguoi dat
        BookingDto completed = bookingService.completeBooking(checkedIn.id(), member.getId());
        assertThat(completed.status()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(reputationService.getScore(leader.getId())).isEqualTo(92);
    }

    @Test
    @DisplayName("Job auto NO_SHOW: đơn quá 15 phút tự chuyển NO_SHOW, -15 điểm, phát event và giải phóng phòng")
    void autoNoShowScheduler_marksOverdueBookingsAndFreesRoom() {
        User leader = createUser("leader.noshow@studymate.test", Role.STUDENT);
        User otherLeader = createUser("leader2.noshow@studymate.test", Role.STUDENT);
        Room room = createRoom("B1-602");
        Room otherRoom = createRoom("B1-602B");

        when(groupLeaderChecker.isGroupLeader(otherLeader.getId(), 602L)).thenReturn(true);

        // Don qua 20 phut chua check-in -> se bi NO_SHOW va giai phong phong B1-602
        LocalDateTime now = LocalDateTime.now();
        Booking overdue = persistApprovedBooking(room, 601L, leader.getId(), now.minusMinutes(20), now.plusHours(1));
        // Don moi tre 5 phut (o phong khac de khong chiem lich phong B1-602) -> chua bi NO_SHOW
        Booking notYetOverdue = persistApprovedBooking(otherRoom, 603L, leader.getId(), now.minusMinutes(5), now.plusHours(2));

        int markedCount = bookingService.processOverdueNoShows(now);
        assertThat(markedCount).isEqualTo(1);

        assertThat(bookingRepository.findById(overdue.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.NO_SHOW);
        assertThat(bookingRepository.findById(notYetOverdue.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.APPROVED);

        // Diem uy tin bi tru 15 va co log
        assertThat(reputationService.getScore(leader.getId())).isEqualTo(85);
        assertThat(reputationService.getRecentLogs(leader.getId())).hasSize(1);

        // Phat BookingNoShowEvent cho Huy lang nghe
        assertThat(applicationEvents.stream(BookingNoShowEvent.class).toList())
                .singleElement()
                .satisfies(ev -> assertThat(ev.bookingId()).isEqualTo(overdue.getId()));

        // Phong da duoc giai phong, nhom khac co the dat lai cung khung gio
        setContext(otherLeader);
        BookingDto rebooked = bookingService.createBooking(
                otherLeader.getId(),
                buildRequest(room.getId(), 602L, now.plusMinutes(5), now.plusMinutes(65))
        );
        assertThat(rebooked.status()).isEqualTo(BookingStatus.PENDING);
    }

    @Test
    @DisplayName("Hủy sát giờ (< 30 phút) bị trừ 5 điểm; điểm < 50 bị chặn đặt phòng mới")
    void lateCancelPenaltyAndLowReputationRestriction() {
        User leader = createUser("leader.rep@studymate.test", Role.STUDENT);
        Room room = createRoom("B1-603");

        when(groupLeaderChecker.isGroupLeader(leader.getId(), 604L)).thenReturn(true);

        LocalDateTime now = LocalDateTime.now();
        Booking approvedSoon = persistApprovedBooking(room, 604L, leader.getId(), now.plusMinutes(15), now.plusHours(2));

        setContext(leader);
        BookingDto cancelled = bookingService.cancelBooking(approvedSoon.getId(), leader.getId());
        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(reputationService.getScore(leader.getId())).isEqualTo(95);

        // Ha diem xuong duoi 50 (45) -> khong dat duoc phong moi
        reputationService.adjustScore(leader.getId(), null, -50, "Phạt nhiều lần");
        assertThat(reputationService.getScore(leader.getId())).isEqualTo(45);

        assertThatThrownBy(() -> bookingService.createBooking(
                leader.getId(),
                buildRequest(room.getId(), 604L, now.plusDays(1), now.plusDays(1).plusHours(1))))
                .isInstanceOf(ReputationService.LowReputationException.class);
    }

    @Test
    @DisplayName("Luật chống ôm phòng: chặn <30p hoặc >180p, chặn >2 đơn active/nhóm, chặn trùng giờ giữa 2 phòng của cùng nhóm")
    void antiHoardingRules_enforceDurationQuotaAndNoGroupOverlap() {
        User leader = createUser("leader.hoard@studymate.test", Role.STUDENT);
        Room room1 = createRoom("B1-604");
        Room room2 = createRoom("B1-605");
        Room room3 = createRoom("B1-606");

        when(groupLeaderChecker.isGroupLeader(leader.getId(), 605L)).thenReturn(true);

        LocalDateTime base = LocalDateTime.now().plusDays(2).withHour(8).withMinute(0).withSecond(0).withNano(0);
        setContext(leader);

        // Thoi luong < 30 phut hoac > 180 phut bi chan
        assertThatThrownBy(() -> bookingService.createBooking(
                leader.getId(), buildRequest(room1.getId(), 605L, base, base.plusMinutes(20))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bookingService.createBooking(
                leader.getId(), buildRequest(room1.getId(), 605L, base, base.plusMinutes(210))))
                .isInstanceOf(IllegalArgumentException.class);

        // Dat don 1 (08:00 - 10:00) o room1
        bookingService.createBooking(leader.getId(), buildRequest(room1.getId(), 605L, base, base.plusHours(2)));

        // Cung nhom dat room2 trung khung gio (09:00 - 11:00) -> bi chan
        assertThatThrownBy(() -> bookingService.createBooking(
                leader.getId(), buildRequest(room2.getId(), 605L, base.plusHours(1), base.plusHours(3))))
                .isInstanceOf(BookingService.BookingConflictException.class);

        // Dat don 2 khong trung gio (14:00 - 16:00) o room2 -> thanh cong
        bookingService.createBooking(leader.getId(), buildRequest(room2.getId(), 605L, base.plusHours(6), base.plusHours(8)));

        // Dat don 3 cho cung nhom (du khac ngay va khac phong) -> vuot qua 2 don active -> bi chan
        assertThatThrownBy(() -> bookingService.createBooking(
                leader.getId(), buildRequest(room3.getId(), 605L, base.plusDays(1), base.plusDays(1).plusHours(2))))
                .isInstanceOf(BookingService.BookingConflictException.class);
    }

    @Test
    @DisplayName("Check-in ngoài khung giờ [-10p, +15p] bị từ chối")
    void checkInOutsideWindow_rejected() {
        User leader = createUser("leader.win@studymate.test", Role.STUDENT);
        User manager = createUser("manager.win@studymate.test", Role.MANAGER);
        Room room = createRoom("B1-607");

        LocalDateTime start = LocalDateTime.now().plusHours(2);
        Booking futureBooking = persistApprovedBooking(room, 606L, leader.getId(), start, start.plusHours(2));

        setContext(manager);
        assertThatThrownBy(() -> bookingService.checkInByManager(futureBooking.getId(), manager.getId()))
                .isInstanceOf(InvalidBookingStateException.class);
    }

    private Booking persistApprovedBooking(Room room, Long groupId, Long userId, LocalDateTime start, LocalDateTime end) {
        LocalDateTime now = LocalDateTime.now();
        Booking b = new Booking();
        b.setRoom(room);
        b.setGroupId(groupId);
        b.setRequestedByUserId(userId);
        b.setStartTime(start);
        b.setEndTime(end);
        b.setPurpose("Học nhóm");
        b.setStatus(BookingStatus.APPROVED);
        b.setCheckInCode("AB23CD");
        b.setCreatedAt(now);
        b.setUpdatedAt(now);
        return bookingRepository.save(b);
    }

    private void setContext(User user) {
        CurrentUser principal = new CurrentUser(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getFullName(),
                user.getRole(),
                user.isEnabled(),
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
    }

    private BookingCreateRequest buildRequest(Long roomId, Long groupId, LocalDateTime start, LocalDateTime end) {
        BookingCreateRequest req = new BookingCreateRequest();
        req.setRoomId(roomId);
        req.setGroupId(groupId);
        req.setStartTime(start);
        req.setEndTime(end);
        req.setPurpose("Ôn tập");
        return req;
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

    private Room createRoom(String code) {
        LocalDateTime now = LocalDateTime.now();
        Room r = new Room();
        r.setCode(code);
        r.setBuilding("B1");
        r.setCapacity(12);
        r.setEquipment("Máy chiếu");
        r.setStatus(RoomStatus.AVAILABLE);
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        return roomRepository.save(r);
    }
}
