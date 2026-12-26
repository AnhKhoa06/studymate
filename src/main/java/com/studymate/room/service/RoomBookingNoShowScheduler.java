package com.studymate.room.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "room.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class RoomBookingNoShowScheduler {

    private final BookingService bookingService;

    public RoomBookingNoShowScheduler(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Scheduled(fixedDelayString = "${room.booking.no-show-check-interval-ms:60000}")
    public void releaseOverdueBookings() {
        bookingService.processOverdueNoShows();
    }
}
