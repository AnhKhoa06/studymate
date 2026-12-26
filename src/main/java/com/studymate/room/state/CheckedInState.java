package com.studymate.room.state;

import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;

import java.time.LocalDateTime;

public class CheckedInState implements BookingState {

    @Override
    public BookingStatus getStatus() {
        return BookingStatus.CHECKED_IN;
    }

    @Override
    public void complete(Booking booking, LocalDateTime now) {
        booking.setStatus(BookingStatus.COMPLETED);
        booking.setUpdatedAt(now);
    }
}
