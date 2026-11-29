package com.studymate.chat.service;

import com.studymate.chat.dto.NotificationDto;
import com.studymate.chat.entity.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationService {

    NotificationDto createNotification(Long userId,
                                       NotificationType type,
                                       String title,
                                       String body,
                                       String link);

    Page<NotificationDto> getNotifications(Long userId, boolean unreadOnly, Pageable pageable);

    long countUnread(Long userId);

    void markAsRead(Long notificationId, Long userId);

    void markAllAsRead(Long userId);

    class NotificationNotFoundException extends RuntimeException {
        public NotificationNotFoundException(String message) {
            super(message);
        }
    }
}
