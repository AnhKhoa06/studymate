package com.studymate.chat.controller;

import com.studymate.chat.service.NotificationService;
import com.studymate.common.security.SecurityUtils;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

// Cấp số thông báo chưa đọc cho mọi trang để chấm đỏ trên chuông hiện ở khắp nơi
@ControllerAdvice
public class UnreadNotificationAdvice {

    private final NotificationService notificationService;

    public UnreadNotificationAdvice(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @ModelAttribute("unreadCount")
    public long unreadCount() {
        return SecurityUtils.getCurrentUserId()
                .map(notificationService::countUnread)
                .orElse(0L);
    }
}