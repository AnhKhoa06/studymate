package com.studymate.room.state;

import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;

import java.time.LocalDateTime;

public class ApprovedState implements BookingState {

    public static final int CHECK_IN_EARLY_MINUTES = 10;
    public static final int CHECK_IN_LATE_MINUTES = 15;

    @Override
    public BookingStatus getStatus() {
        return BookingStatus.APPROVED;
    }

    @Override
    public void cancel(Booking booking, LocalDateTime now) {
        if (!booking.getStartTime().isAfter(now)) {
            throw new InvalidBookingStateException("Không thể hủy đặt phòng khi đã đến hoặc qua giờ bắt đầu");
        }
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setUpdatedAt(now);
    }

    @Override
    public void checkIn(Booking booking, Long actorUserId, LocalDateTime now) {
        if (actorUserId == null) {
            throw new IllegalArgumentException("Thiếu thông tin người thực hiện check-in");
        }
        LocalDateTime earliest = booking.getStartTime().minusMinutes(CHECK_IN_EARLY_MINUTES);
        LocalDateTime latest = booking.getStartTime().plusMinutes(CHECK_IN_LATE_MINUTES);
        if (now.isBefore(earliest) || now.isAfter(latest)) {
            throw new InvalidBookingStateException(
                    "Chỉ có thể check-in từ 10 phút trước đến 15 phút sau giờ bắt đầu");
        }
        booking.setStatus(BookingStatus.CHECKED_IN);
        booking.setCheckedInAt(now);
        booking.setCheckedInByUserId(actorUserId);
        booking.setUpdatedAt(now);
    }

    @Override
    public void markNoShow(Booking booking, LocalDateTime now) {
        LocalDateTime deadline = booking.getStartTime().plusMinutes(CHECK_IN_LATE_MINUTES);
        if (!now.isAfter(deadline)) {
            throw new InvalidBookingStateException(
                    "Chưa quá hạn 15 phút check-in để đánh dấu vắng mặt");
        }
        booking.setStatus(BookingStatus.NO_SHOW);
        booking.setUpdatedAt(now);
    }
}
