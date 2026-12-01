package com.studymate.room.service;

import com.studymate.room.entity.BookingStatus;
import com.studymate.room.repository.BookingRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PendingBookingCounter {

    private final BookingRepository bookingRepository;

    public PendingBookingCounter(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public long countPending() {
        return bookingRepository.countByStatus(BookingStatus.PENDING);
    }
}