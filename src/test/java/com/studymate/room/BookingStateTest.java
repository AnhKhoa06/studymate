package com.studymate.room;

import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.state.BookingStateFactory;
import com.studymate.room.state.InvalidBookingStateException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingStateTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 8, 0);

    @Test
    @DisplayName("PENDING: cho phép approve, reject, cancel; từ chối checkIn, markNoShow, complete")
    void pending_allowsApproveRejectCancelAndRejectsOthers() {
        Booking b1 = bookingWithStatus(BookingStatus.PENDING);
        BookingStateFactory.from(b1.getStatus()).approve(b1, 99L, NOW);
        assertThat(b1.getStatus()).isEqualTo(BookingStatus.APPROVED);
        assertThat(b1.getReviewedByUserId()).isEqualTo(99L);
        assertThat(b1.getReviewedAt()).isEqualTo(NOW);

        Booking b2 = bookingWithStatus(BookingStatus.PENDING);
        BookingStateFactory.from(b2.getStatus()).reject(b2, 99L, "  Phòng bảo trì đột xuất  ", NOW);
        assertThat(b2.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThat(b2.getRejectionReason()).isEqualTo("Phòng bảo trì đột xuất");

        Booking b3 = bookingWithStatus(BookingStatus.PENDING);
        BookingStateFactory.from(b3.getStatus()).cancel(b3, NOW);
        assertThat(b3.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        Booking b4 = bookingWithStatus(BookingStatus.PENDING);
        assertThatThrownBy(() -> BookingStateFactory.from(b4.getStatus()).reject(b4, 99L, "   ", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(b4.getStatus()).checkIn(b4, 10L, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(b4.getStatus()).markNoShow(b4, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(b4.getStatus()).complete(b4, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
    }

    @Test
    @DisplayName("APPROVED: cho phép cancel trước giờ, checkIn trong [-10p, +15p], markNoShow sau +15p; từ chối nhảy thẳng complete")
    void approved_transitionsAndValidations() {
        Booking futureApproved = bookingWithStatus(BookingStatus.APPROVED);
        futureApproved.setStartTime(NOW.plusHours(1));
        BookingStateFactory.from(futureApproved.getStatus()).cancel(futureApproved, NOW);
        assertThat(futureApproved.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        Booking startedApproved = bookingWithStatus(BookingStatus.APPROVED);
        startedApproved.setStartTime(NOW);
        assertThatThrownBy(() -> BookingStateFactory.from(startedApproved.getStatus()).cancel(startedApproved, NOW))
                .isInstanceOf(InvalidBookingStateException.class);

        // Check-in dung khung [-10 phut, +15 phut] -> CHECKED_IN
        Booking forCheckIn = bookingWithStatus(BookingStatus.APPROVED);
        forCheckIn.setStartTime(NOW);
        BookingStateFactory.from(forCheckIn.getStatus()).checkIn(forCheckIn, 12L, NOW.minusMinutes(10));
        assertThat(forCheckIn.getStatus()).isEqualTo(BookingStatus.CHECKED_IN);
        assertThat(forCheckIn.getCheckedInByUserId()).isEqualTo(12L);

        // Check-in qua som hoac qua muon bi tu choi
        Booking tooEarly = bookingWithStatus(BookingStatus.APPROVED);
        tooEarly.setStartTime(NOW.plusMinutes(20));
        assertThatThrownBy(() -> BookingStateFactory.from(tooEarly.getStatus()).checkIn(tooEarly, 12L, NOW))
                .isInstanceOf(InvalidBookingStateException.class);

        Booking tooLate = bookingWithStatus(BookingStatus.APPROVED);
        tooLate.setStartTime(NOW.minusMinutes(16));
        assertThatThrownBy(() -> BookingStateFactory.from(tooLate.getStatus()).checkIn(tooLate, 12L, NOW))
                .isInstanceOf(InvalidBookingStateException.class);

        // markNoShow chi hop le khi qua 15 phut
        Booking notOverdue = bookingWithStatus(BookingStatus.APPROVED);
        notOverdue.setStartTime(NOW.minusMinutes(15));
        assertThatThrownBy(() -> BookingStateFactory.from(notOverdue.getStatus()).markNoShow(notOverdue, NOW))
                .isInstanceOf(InvalidBookingStateException.class);

        Booking overdue = bookingWithStatus(BookingStatus.APPROVED);
        overdue.setStartTime(NOW.minusMinutes(16));
        BookingStateFactory.from(overdue.getStatus()).markNoShow(overdue, NOW);
        assertThat(overdue.getStatus()).isEqualTo(BookingStatus.NO_SHOW);

        // Khong cho nhay coc APPROVED -> COMPLETED hoac approve/reject lai
        Booking approved = bookingWithStatus(BookingStatus.APPROVED);
        assertThatThrownBy(() -> BookingStateFactory.from(approved.getStatus()).complete(approved, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(approved.getStatus()).approve(approved, 99L, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(approved.getStatus()).reject(approved, 99L, "Lý do", NOW))
                .isInstanceOf(InvalidBookingStateException.class);
    }

    @Test
    @DisplayName("CHECKED_IN: chỉ cho phép complete -> COMPLETED, từ chối các hành động khác")
    void checkedIn_onlyAllowsComplete() {
        Booking checkedIn = bookingWithStatus(BookingStatus.CHECKED_IN);
        BookingStateFactory.from(checkedIn.getStatus()).complete(checkedIn, NOW);
        assertThat(checkedIn.getStatus()).isEqualTo(BookingStatus.COMPLETED);

        Booking checkedIn2 = bookingWithStatus(BookingStatus.CHECKED_IN);
        assertThatThrownBy(() -> BookingStateFactory.from(checkedIn2.getStatus()).approve(checkedIn2, 99L, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(checkedIn2.getStatus()).reject(checkedIn2, 99L, "Lý do", NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(checkedIn2.getStatus()).cancel(checkedIn2, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(checkedIn2.getStatus()).checkIn(checkedIn2, 12L, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
        assertThatThrownBy(() -> BookingStateFactory.from(checkedIn2.getStatus()).markNoShow(checkedIn2, NOW))
                .isInstanceOf(InvalidBookingStateException.class);
    }

    @Test
    @DisplayName("REJECTED, CANCELLED, COMPLETED, NO_SHOW: trạng thái kết thúc, từ chối mọi chuyển đổi")
    void terminalStates_rejectAllTransitions() {
        for (BookingStatus terminal : new BookingStatus[]{
                BookingStatus.REJECTED,
                BookingStatus.CANCELLED,
                BookingStatus.COMPLETED,
                BookingStatus.NO_SHOW
        }) {
            Booking booking = bookingWithStatus(terminal);
            assertThatThrownBy(() -> BookingStateFactory.from(booking.getStatus()).approve(booking, 99L, NOW))
                    .isInstanceOf(InvalidBookingStateException.class);
            assertThatThrownBy(() -> BookingStateFactory.from(booking.getStatus()).reject(booking, 99L, "Lý do", NOW))
                    .isInstanceOf(InvalidBookingStateException.class);
            assertThatThrownBy(() -> BookingStateFactory.from(booking.getStatus()).cancel(booking, NOW))
                    .isInstanceOf(InvalidBookingStateException.class);
            assertThatThrownBy(() -> BookingStateFactory.from(booking.getStatus()).checkIn(booking, 12L, NOW))
                    .isInstanceOf(InvalidBookingStateException.class);
            assertThatThrownBy(() -> BookingStateFactory.from(booking.getStatus()).markNoShow(booking, NOW))
                    .isInstanceOf(InvalidBookingStateException.class);
            assertThatThrownBy(() -> BookingStateFactory.from(booking.getStatus()).complete(booking, NOW))
                    .isInstanceOf(InvalidBookingStateException.class);
        }
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking b = new Booking();
        b.setStatus(status);
        b.setStartTime(NOW.plusHours(2));
        b.setEndTime(NOW.plusHours(4));
        return b;
    }
}
