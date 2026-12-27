package com.studymate.chat;

import com.studymate.chat.entity.NotificationType;
import com.studymate.chat.service.NotificationEventListener;
import com.studymate.chat.service.NotificationService;
import com.studymate.common.event.InvitationAcceptedEvent;
import com.studymate.common.event.InvitationSentEvent;
import com.studymate.common.event.SchedulePollFinalizedEvent;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.room.event.BookingApprovedEvent;
import com.studymate.room.event.BookingCancelledEvent;
import com.studymate.room.event.BookingNoShowEvent;
import com.studymate.room.event.BookingRejectedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {

    @Mock
    private NotificationService notificationService;

    @Mock
    private GroupService groupService;

    @InjectMocks
    private NotificationEventListener listener;

    @Test
    @DisplayName("InvitationSentEvent tao thong bao cho nguoi duoc moi")
    void onInvitationSent_notifiesInvitedUser() {
        listener.onInvitationSent(new InvitationSentEvent(1L, "Nhom OOP", 20L, 10L));

        verify(notificationService).createNotification(
                eq(20L), eq(NotificationType.INVITATION_SENT), anyString(), anyString(), eq("/groups"));
    }

    @Test
    @DisplayName("InvitationAcceptedEvent tao thong bao cho truong nhom")
    void onInvitationAccepted_notifiesLeader() {
        when(groupService.findById(1L)).thenReturn(Optional.of(
                new GroupSummaryDto(1L, "Nhom OOP", "INT2204", "OOP", 5, 2, 10L)));

        listener.onInvitationAccepted(new InvitationAcceptedEvent(1L, "Nhom OOP", 20L, "Nguyen Van B"));

        verify(notificationService).createNotification(
                eq(10L), eq(NotificationType.INVITATION_ACCEPTED), anyString(), anyString(), eq("/groups/1"));
    }

    @Test
    @DisplayName("BookingApprovedEvent tao thong bao cho tat ca thanh vien nhom")
    void onBookingApproved_notifiesAllGroupMembers() {
        when(groupService.getMemberUserIds(1L)).thenReturn(List.of(10L, 20L));
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 1, 10, 0);

        listener.onBookingApproved(new BookingApprovedEvent(5L, 2L, "B1-201", 1L, 10L, 99L, start, end));

        verify(notificationService).createNotification(
                eq(10L), eq(NotificationType.BOOKING_APPROVED), anyString(), anyString(), eq("/bookings"));
        verify(notificationService).createNotification(
                eq(20L), eq(NotificationType.BOOKING_APPROVED), anyString(), anyString(), eq("/bookings"));
    }

    @Test
    @DisplayName("BookingRejectedEvent tao thong bao cho nguoi dat phong")
    void onBookingRejected_notifiesRequester() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 1, 10, 0);

        listener.onBookingRejected(new BookingRejectedEvent(5L, 2L, "B1-201", 1L, 10L, 99L, "Phong bao tri", start, end));

        verify(notificationService).createNotification(
                eq(10L), eq(NotificationType.BOOKING_REJECTED), anyString(), anyString(), eq("/bookings"));
    }

    @Test
    @DisplayName("BookingCancelledEvent tao thong bao cho tat ca thanh vien nhom")
    void onBookingCancelled_notifiesAllGroupMembers() {
        when(groupService.getMemberUserIds(1L)).thenReturn(List.of(10L, 20L));
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 1, 10, 0);

        listener.onBookingCancelled(new BookingCancelledEvent(5L, 2L, "B1-201", 1L, 10L, start, end));

        verify(notificationService).createNotification(
                eq(10L), eq(NotificationType.BOOKING_CANCELLED), anyString(), anyString(), eq("/bookings"));
        verify(notificationService).createNotification(
                eq(20L), eq(NotificationType.BOOKING_CANCELLED), anyString(), anyString(), eq("/bookings"));
    }

    @Test
    @DisplayName("BookingNoShowEvent tao thong bao cho tat ca thanh vien nhom")
    void onBookingNoShow_notifiesAllGroupMembers() {
        when(groupService.getMemberUserIds(1L)).thenReturn(List.of(10L, 20L));
        LocalDateTime start = LocalDateTime.of(2026, 12, 27, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 27, 10, 0);

        listener.onBookingNoShow(new BookingNoShowEvent(7L, 2L, "B1-202", 1L, 10L, start, end));

        verify(notificationService).createNotification(
                eq(10L), eq(NotificationType.BOOKING_NO_SHOW), anyString(), anyString(), eq("/bookings"));
        verify(notificationService).createNotification(
                eq(20L), eq(NotificationType.BOOKING_NO_SHOW), anyString(), anyString(), eq("/bookings"));
    }

    @Test
    @DisplayName("SchedulePollFinalizedEvent tao thong bao cho tat ca thanh vien nhom")
    void onSchedulePollFinalized_notifiesAllGroupMembers() {
        when(groupService.getMemberUserIds(1L)).thenReturn(List.of(10L, 20L));

        listener.onSchedulePollFinalized(new SchedulePollFinalizedEvent(
                1L, "Nhom OOP", 99L, "Chot lich tuan 10",
                LocalDate.of(2026, 12, 28), LocalTime.of(9, 0), LocalTime.of(11, 0), 10L));

        verify(notificationService).createNotification(
                eq(10L), eq(NotificationType.SCHEDULE_POLL_FINALIZED), anyString(), anyString(), eq("/groups/1#polls"));
        verify(notificationService).createNotification(
                eq(20L), eq(NotificationType.SCHEDULE_POLL_FINALIZED), anyString(), anyString(), eq("/groups/1#polls"));
    }
}
