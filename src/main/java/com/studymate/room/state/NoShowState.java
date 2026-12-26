package com.studymate.room.state;

import com.studymate.room.entity.BookingStatus;

public class NoShowState implements BookingState {

    @Override
    public BookingStatus getStatus() {
        return BookingStatus.NO_SHOW;
    }
}
