package com.studymate.room.controller;

import com.studymate.common.security.SecurityUtils;
import com.studymate.room.service.PendingBookingCounter;
import com.studymate.user.entity.Role;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

// Chỉ truy vấn khi người dùng là MANAGER, các role khác trả 0
@ControllerAdvice
public class PendingBookingBadgeAdvice {

    private final PendingBookingCounter counter;

    public PendingBookingBadgeAdvice(PendingBookingCounter counter) {
        this.counter = counter;
    }

    @ModelAttribute("pendingBookingCount")
    public long pendingBookingCount() {
        return SecurityUtils.getCurrentRole()
                .filter(role -> role == Role.MANAGER)
                .map(role -> counter.countPending())
                .orElse(0L);
    }
}