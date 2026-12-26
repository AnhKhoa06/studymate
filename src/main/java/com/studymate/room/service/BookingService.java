package com.studymate.room.service;

import com.studymate.room.dto.BookingCreateRequest;
import com.studymate.room.dto.BookingDto;
import com.studymate.room.dto.RoomSlotDto;
import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomStatus;
import com.studymate.room.event.BookingApprovedEvent;
import com.studymate.room.event.BookingCancelledEvent;
import com.studymate.room.event.BookingNoShowEvent;
import com.studymate.room.event.BookingRejectedEvent;
import com.studymate.room.repository.BookingRepository;
import com.studymate.room.repository.RoomRepository;
import com.studymate.room.state.ApprovedState;
import com.studymate.room.state.BookingStateFactory;
import com.studymate.room.state.InvalidBookingStateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class BookingService {

    public static final long MIN_DURATION_MINUTES = 30;
    public static final long MAX_DURATION_MINUTES = 180;
    public static final long MAX_ACTIVE_BOOKINGS_PER_GROUP = 2;
    public static final long LATE_CANCEL_THRESHOLD_MINUTES = 30;
    public static final long ON_TIME_COMPLETE_GRACE_MINUTES = 15;

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    // Bo ky tu de doc (bo 0, O, 1, I, L) cho ma check-in 6 ky tu
    private static final String CHECK_IN_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int CHECK_IN_CODE_LENGTH = 6;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final BookingRepository bookingRepository;
    private final RoomRepository roomRepository;
    private final GroupLeaderChecker groupLeaderChecker;
    private final GroupMembershipChecker groupMembershipChecker;
    private final ApplicationEventPublisher eventPublisher;
    private final RoomAvailabilityGuard availabilityGuard;
    private final ReputationService reputationService;
    private final TransactionTemplate requiresNewTransaction;

    public BookingService(BookingRepository bookingRepository,
                          RoomRepository roomRepository,
                          GroupLeaderChecker groupLeaderChecker,
                          GroupMembershipChecker groupMembershipChecker,
                          ApplicationEventPublisher eventPublisher,
                          RoomAvailabilityGuard availabilityGuard,
                          ReputationService reputationService,
                          PlatformTransactionManager transactionManager) {
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
        this.groupLeaderChecker = groupLeaderChecker;
        this.groupMembershipChecker = groupMembershipChecker;
        this.eventPublisher = eventPublisher;
        this.availabilityGuard = availabilityGuard;
        this.reputationService = reputationService;
        this.requiresNewTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // Dung READ_COMMITTED + khoa bi quan FOR UPDATE tren ban ghi Room de hai giao dich dong thoi
    // cho nhau va luon doc duoc booking vua commit, tranh dat trung phong.
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BookingDto createBooking(Long currentUserId, BookingCreateRequest request) {
        if (currentUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        validateBookingTime(request);

        if (!groupLeaderChecker.isGroupLeader(currentUserId, request.getGroupId())) {
            throw new AccessDeniedException("Chỉ trưởng nhóm mới có quyền đặt phòng cho nhóm");
        }

        reputationService.assertEligibleForBooking(currentUserId);

        Room room = roomRepository.findByIdForUpdate(request.getRoomId())
                .orElseThrow(() -> new RoomService.RoomNotFoundException("Không tìm thấy phòng học"));

        if (room.getStatus() != RoomStatus.AVAILABLE) {
            throw new RoomUnavailableException("Phòng học hiện không sẵn sàng để đặt");
        }

        // Luat chong om phong: gioi han toi da 2 don dang giu cho va khong dat 2 phong trung gio cho cung nhom
        long activeCount = bookingRepository.countByGroupIdAndStatusIn(
                request.getGroupId(), BookingStatus.ACTIVE_STATUSES);
        if (activeCount >= MAX_ACTIVE_BOOKINGS_PER_GROUP) {
            throw new BookingConflictException(
                    "Nhóm đã đạt giới hạn tối đa " + MAX_ACTIVE_BOOKINGS_PER_GROUP
                            + " lượt đặt phòng đang hoạt động cùng lúc.");
        }

        boolean groupOverlapped = bookingRepository.existsOverlappingBookingForGroup(
                request.getGroupId(),
                request.getStartTime(),
                request.getEndTime(),
                BookingStatus.ACTIVE_STATUSES
        );
        if (groupOverlapped) {
            throw new BookingConflictException("Nhóm đã có lịch đặt phòng khác trùng trong khung giờ này");
        }

        boolean overlapped = bookingRepository.existsOverlappingBooking(
                room.getId(),
                request.getStartTime(),
                request.getEndTime(),
                BookingStatus.ACTIVE_STATUSES
        );
        if (overlapped) {
            throw new BookingConflictException("Phòng học đã có lịch đặt trong khung giờ này");
        }

        // Chan them khung gio bi khoa hoac co lich hoc chinh khoa
        availabilityGuard.assertNotBlocked(room, request.getStartTime(), request.getEndTime());

        LocalDateTime now = LocalDateTime.now();
        Booking booking = new Booking();
        booking.setRoom(room);
        booking.setGroupId(request.getGroupId());
        booking.setRequestedByUserId(currentUserId);
        booking.setStartTime(request.getStartTime());
        booking.setEndTime(request.getEndTime());
        booking.setPurpose(request.getPurpose() != null ? request.getPurpose().trim() : "");
        booking.setStatus(BookingStatus.PENDING);
        booking.setCreatedAt(now);
        booking.setUpdatedAt(now);

        Booking saved = bookingRepository.save(booking);
        return toDto(saved);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public BookingDto approveBooking(Long bookingId, Long managerUserId) {
        if (managerUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingForUpdateOrThrow(bookingId);
        if (booking.getStatus() == BookingStatus.PENDING) {
            availabilityGuard.assertNotBlocked(booking.getRoom(), booking.getStartTime(), booking.getEndTime());
        }
        BookingStateFactory.from(booking.getStatus()).approve(booking, managerUserId, LocalDateTime.now());
        if (booking.getCheckInCode() == null || booking.getCheckInCode().isBlank()) {
            booking.setCheckInCode(generateCheckInCode());
        }
        Booking saved = bookingRepository.save(booking);
        eventPublisher.publishEvent(new BookingApprovedEvent(
                saved.getId(),
                saved.getRoom().getId(),
                saved.getRoom().getCode(),
                saved.getGroupId(),
                saved.getRequestedByUserId(),
                managerUserId,
                saved.getStartTime(),
                saved.getEndTime()
        ));
        return toDto(saved);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public BookingDto rejectBooking(Long bookingId, Long managerUserId, String reason) {
        if (managerUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingForUpdateOrThrow(bookingId);
        BookingStateFactory.from(booking.getStatus()).reject(booking, managerUserId, reason, LocalDateTime.now());
        Booking saved = bookingRepository.save(booking);
        eventPublisher.publishEvent(new BookingRejectedEvent(
                saved.getId(),
                saved.getRoom().getId(),
                saved.getRoom().getCode(),
                saved.getGroupId(),
                saved.getRequestedByUserId(),
                managerUserId,
                saved.getRejectionReason(),
                saved.getStartTime(),
                saved.getEndTime()
        ));
        return toDto(saved);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public BookingDto checkInByStudent(Long bookingId, Long currentUserId, String code) {
        if (currentUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingForUpdateOrThrow(bookingId);
        if (!isBookingOwnerOrMember(booking, currentUserId)) {
            throw new AccessDeniedException("Bạn không có quyền check-in cho đơn đặt phòng của nhóm khác");
        }
        String normalizedCode = code != null ? code.trim() : "";
        if (booking.getCheckInCode() == null || !booking.getCheckInCode().equalsIgnoreCase(normalizedCode)) {
            throw new IllegalArgumentException("Mã check-in 6 ký tự không chính xác");
        }
        BookingStateFactory.from(booking.getStatus()).checkIn(booking, currentUserId, LocalDateTime.now());
        return toDto(bookingRepository.save(booking));
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public BookingDto checkInByManager(Long bookingId, Long managerUserId) {
        if (managerUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingForUpdateOrThrow(bookingId);
        BookingStateFactory.from(booking.getStatus()).checkIn(booking, managerUserId, LocalDateTime.now());
        return toDto(bookingRepository.save(booking));
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public BookingDto cancelBooking(Long bookingId, Long currentUserId) {
        if (currentUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingForUpdateOrThrow(bookingId);
        if (!isBookingOwnerOrLeader(booking, currentUserId)) {
            throw new AccessDeniedException("Bạn không có quyền hủy đặt phòng của nhóm khác");
        }
        BookingStatus previousStatus = booking.getStatus();
        LocalDateTime now = LocalDateTime.now();
        BookingStateFactory.from(previousStatus).cancel(booking, now);
        Booking saved = bookingRepository.save(booking);

        // Huy don da duyet sat gio (< 30 phut) bi tru diem uy tin
        if (previousStatus == BookingStatus.APPROVED
                && now.isAfter(saved.getStartTime().minusMinutes(LATE_CANCEL_THRESHOLD_MINUTES))) {
            reputationService.adjustScore(
                    saved.getRequestedByUserId(),
                    saved.getId(),
                    ReputationService.PENALTY_LATE_CANCEL,
                    "Hủy đặt phòng sát giờ (< 30 phút)"
            );
        }

        eventPublisher.publishEvent(new BookingCancelledEvent(
                saved.getId(),
                saved.getRoom().getId(),
                saved.getRoom().getCode(),
                saved.getGroupId(),
                currentUserId,
                saved.getStartTime(),
                saved.getEndTime()
        ));
        return toDto(saved);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public BookingDto completeBooking(Long bookingId, Long currentUserId) {
        if (currentUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingForUpdateOrThrow(bookingId);
        if (!isBookingOwnerOrMember(booking, currentUserId)) {
            throw new AccessDeniedException("Bạn không có quyền trả phòng cho nhóm khác");
        }
        LocalDateTime now = LocalDateTime.now();
        BookingStateFactory.from(booking.getStatus()).complete(booking, now);
        Booking saved = bookingRepository.save(booking);

        if (!now.isAfter(saved.getEndTime().plusMinutes(ON_TIME_COMPLETE_GRACE_MINUTES))) {
            reputationService.adjustScore(
                    saved.getRequestedByUserId(),
                    saved.getId(),
                    ReputationService.REWARD_ON_TIME_COMPLETE,
                    "Trả phòng đúng hẹn"
            );
        }
        return toDto(saved);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public void deleteBookingHistory(Long bookingId, Long currentUserId) {
        if (currentUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = findBookingOrThrow(bookingId);
        if (!isBookingOwnerOrLeader(booking, currentUserId)) {
            throw new AccessDeniedException("Bạn không có quyền xóa lịch sử đặt phòng của nhóm khác");
        }
        if (booking.getStatus().isOccupyingRoom()) {
            throw new InvalidBookingStateException(
                    "Không thể xóa đơn đang chờ duyệt hoặc đang sử dụng. Vui lòng hủy hoặc trả phòng trước.");
        }
        bookingRepository.delete(booking);
    }

    // Goi tu @Scheduled job nen khong gan @PreAuthorize; moi don chay trong transaction doc lap + khoa bi quan
    public int processOverdueNoShows() {
        return processOverdueNoShows(LocalDateTime.now());
    }

    public int processOverdueNoShows(LocalDateTime now) {
        LocalDateTime cutoff = now.minusMinutes(ApprovedState.CHECK_IN_LATE_MINUTES);
        List<Long> overdueIds = bookingRepository.findOverdueApprovedBookingIds(cutoff);
        int processed = 0;
        for (Long bookingId : overdueIds) {
            try {
                Boolean marked = requiresNewTransaction.execute(status -> markSingleBookingNoShow(bookingId, now));
                if (Boolean.TRUE.equals(marked)) {
                    processed++;
                }
            } catch (InvalidBookingStateException | OptimisticLockingFailureException ex) {
                log.debug("Bo qua danh dau NO_SHOW cho don {}: {}", bookingId, ex.getMessage());
            }
        }
        return processed;
    }

    private boolean markSingleBookingNoShow(Long bookingId, LocalDateTime now) {
        Booking booking = bookingRepository.findByIdForUpdateWithRoom(bookingId).orElse(null);
        if (booking == null || booking.getStatus() != BookingStatus.APPROVED) {
            return false;
        }
        BookingStateFactory.from(booking.getStatus()).markNoShow(booking, now);
        Booking saved = bookingRepository.save(booking);
        reputationService.adjustScore(
                saved.getRequestedByUserId(),
                saved.getId(),
                ReputationService.PENALTY_NO_SHOW,
                "Vắng mặt không check-in quá 15 phút (NO_SHOW)"
        );
        eventPublisher.publishEvent(new BookingNoShowEvent(
                saved.getId(),
                saved.getRoom().getId(),
                saved.getRoom().getCode(),
                saved.getGroupId(),
                saved.getRequestedByUserId(),
                saved.getStartTime(),
                saved.getEndTime()
        ));
        return true;
    }

    private boolean isBookingOwnerOrLeader(Booking booking, Long userId) {
        return Objects.equals(booking.getRequestedByUserId(), userId)
                || groupLeaderChecker.isGroupLeader(userId, booking.getGroupId());
    }

    private boolean isBookingOwnerOrMember(Booking booking, Long userId) {
        return isBookingOwnerOrLeader(booking, userId)
                || groupMembershipChecker.isGroupMember(userId, booking.getGroupId());
    }

    // Tai lich dat trong ngay cua nhieu phong bang 1 truy van gom nhom theo roomId, tranh N+1
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<Long, List<BookingDto>> findDailySchedulesForRooms(Collection<Long> roomIds, LocalDate date) {
        if (roomIds == null || roomIds.isEmpty()) {
            return Collections.emptyMap();
        }
        LocalDate targetDate = date != null ? date : LocalDate.now();
        LocalDateTime dayStart = targetDate.atStartOfDay();
        LocalDateTime dayEnd = targetDate.plusDays(1).atStartOfDay();
        return bookingRepository.findBookingsForRoomsInRange(roomIds, dayStart, dayEnd, BookingStatus.ACTIVE_STATUSES)
                .stream()
                .collect(Collectors.groupingBy(BookingDto::roomId));
    }

    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<Long, List<RoomSlotDto>> findBlockedSlotsForRooms(Collection<Long> roomIds, LocalDate date) {
        return availabilityGuard.findBusySlots(roomIds, date);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public Page<BookingDto> findStudentBookings(Long userId, BookingStatus status, Pageable pageable) {
        if (userId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        return bookingRepository.findByRequestedByUserIdAndStatus(userId, status, pageable);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public Page<BookingDto> findStudentAndGroupBookings(Long userId,
                                                        Collection<Long> groupIds,
                                                        BookingStatus status,
                                                        Pageable pageable) {
        if (userId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        boolean hasGroups = groupIds != null && !groupIds.isEmpty();
        Collection<Long> safeGroupIds = hasGroups ? groupIds : List.of(-1L);
        return bookingRepository.findStudentOrGroupBookings(userId, hasGroups, safeGroupIds, status, pageable);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public Page<BookingDto> searchBookingsForManager(BookingStatus status, String keyword, Pageable pageable) {
        String normalizedKeyword = (keyword == null || keyword.trim().isEmpty()) ? null : keyword.trim();
        return bookingRepository.searchBookings(status, normalizedKeyword, pageable);
    }

    private Booking findBookingOrThrow(Long bookingId) {
        return bookingRepository.findByIdWithRoom(bookingId)
                .orElseThrow(() -> new BookingNotFoundException("Không tìm thấy đơn đặt phòng"));
    }

    private Booking findBookingForUpdateOrThrow(Long bookingId) {
        return bookingRepository.findByIdForUpdateWithRoom(bookingId)
                .orElseThrow(() -> new BookingNotFoundException("Không tìm thấy đơn đặt phòng"));
    }

    private void validateBookingTime(BookingCreateRequest request) {
        if (request == null || request.getStartTime() == null || request.getEndTime() == null) {
            throw new IllegalArgumentException("Thời gian đặt phòng không hợp lệ");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new IllegalArgumentException("Thời gian kết thúc phải sau thời gian bắt đầu");
        }
        if (request.getStartTime().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Không thể đặt phòng trong quá khứ");
        }
        long minutes = Duration.between(request.getStartTime(), request.getEndTime()).toMinutes();
        if (minutes < MIN_DURATION_MINUTES || minutes > MAX_DURATION_MINUTES) {
            throw new IllegalArgumentException(
                    "Thời lượng mỗi lượt đặt phòng phải từ " + MIN_DURATION_MINUTES
                            + " phút đến tối đa " + MAX_DURATION_MINUTES + " phút (3 giờ)");
        }
    }

    private String generateCheckInCode() {
        StringBuilder sb = new StringBuilder(CHECK_IN_CODE_LENGTH);
        for (int i = 0; i < CHECK_IN_CODE_LENGTH; i++) {
            sb.append(CHECK_IN_ALPHABET.charAt(SECURE_RANDOM.nextInt(CHECK_IN_ALPHABET.length())));
        }
        return sb.toString();
    }

    // groupName va requesterFullName null o day vi chi dung cho flash message sau mutation,
    // khong hien thi trong template. Template luon dung du lieu tu JPQL query co JOIN.
    private BookingDto toDto(Booking booking) {
        Room room = booking.getRoom();
        return new BookingDto(
                booking.getId(),
                room.getId(),
                room.getCode(),
                room.getBuilding(),
                booking.getGroupId(),
                null,
                booking.getRequestedByUserId(),
                null,
                reputationService.getScore(booking.getRequestedByUserId()),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getPurpose(),
                booking.getStatus(),
                booking.getRejectionReason(),
                booking.getReviewedByUserId(),
                booking.getReviewedAt(),
                booking.getCheckInCode(),
                booking.getCheckedInAt(),
                booking.getCheckedInByUserId(),
                booking.getCreatedAt()
        );
    }

    public static class BookingConflictException extends RuntimeException {
        public BookingConflictException(String message) {
            super(message);
        }
    }

    public static class RoomUnavailableException extends RuntimeException {
        public RoomUnavailableException(String message) {
            super(message);
        }
    }

    public static class BookingNotFoundException extends RuntimeException {
        public BookingNotFoundException(String message) {
            super(message);
        }
    }
}
