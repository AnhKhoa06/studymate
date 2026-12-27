package com.studymate.chat.service;

import com.studymate.chat.entity.NotificationType;
import com.studymate.common.event.InvitationAcceptedEvent;
import com.studymate.common.event.InvitationDeclinedEvent;
import com.studymate.common.event.InvitationSentEvent;
import com.studymate.common.event.MemberLeftEvent;
import com.studymate.common.event.MemberRemovedEvent;
import com.studymate.common.event.SchedulePollFinalizedEvent;
import com.studymate.group.service.GroupService;
import com.studymate.room.event.BookingApprovedEvent;
import com.studymate.room.event.BookingCancelledEvent;
import com.studymate.room.event.BookingNoShowEvent;
import com.studymate.room.event.BookingRejectedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Observer lang nghe cac su kien tu module group (common.event) va room (room.event)
 * de tao thong bao cho nguoi dung lien quan.
 */
@Component
public class NotificationEventListener {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final NotificationService notificationService;
    private final GroupService groupService;

    public NotificationEventListener(NotificationService notificationService,
                                     GroupService groupService) {
        this.notificationService = notificationService;
        this.groupService = groupService;
    }

    @EventListener
    public void onInvitationSent(InvitationSentEvent event) {
        notificationService.createNotification(
                event.invitedUserId(),
                NotificationType.INVITATION_SENT,
                "Lời mời tham gia nhóm",
                "Bạn nhận được lời mời tham gia nhóm \"" + event.groupName() + "\".",
                "/groups"
        );
    }

    @EventListener
    public void onInvitationAccepted(InvitationAcceptedEvent event) {
        groupService.findById(event.groupId()).ifPresent(group ->
                notificationService.createNotification(
                        group.leaderId(),
                        NotificationType.INVITATION_ACCEPTED,
                        "Thành viên mới tham gia nhóm",
                        event.newMemberFullName() + " đã chấp nhận lời mời vào nhóm \"" + event.groupName() + "\".",
                        "/groups/" + event.groupId()
                )
        );
    }

    @EventListener
    public void onInvitationDeclined(InvitationDeclinedEvent event) {
        groupService.findById(event.groupId()).ifPresent(group ->
                notificationService.createNotification(
                        group.leaderId(),
                        NotificationType.INVITATION_DECLINED,
                        "Lời mời bị từ chối",
                        "Một sinh viên đã từ chối lời mời tham gia nhóm \"" + event.groupName() + "\".",
                        "/groups/" + event.groupId()
                )
        );
    }

    @EventListener
    public void onMemberRemoved(MemberRemovedEvent event) {
        notificationService.createNotification(
                event.removedUserId(),
                NotificationType.MEMBER_REMOVED,
                "Bạn đã bị xóa khỏi nhóm",
                "Trưởng nhóm đã xóa bạn khỏi nhóm \"" + event.groupName() + "\".",
                "/groups"
        );
    }

    @EventListener
    public void onMemberLeft(MemberLeftEvent event) {
        groupService.findById(event.groupId()).ifPresent(group ->
                notificationService.createNotification(
                        group.leaderId(),
                        NotificationType.MEMBER_LEFT,
                        "Thành viên rời nhóm",
                        "Một thành viên đã rời khỏi nhóm \"" + event.groupName() + "\".",
                        "/groups/" + event.groupId()
                )
        );
    }

    @EventListener
    public void onBookingApproved(BookingApprovedEvent event) {
        List<Long> recipients = groupService.getMemberUserIds(event.groupId());
        if (recipients.isEmpty() && event.requestedByUserId() != null) {
            recipients = List.of(event.requestedByUserId());
        }
        String timeRange = formatTimeRange(event.startTime(), event.endTime());
        for (Long userId : recipients) {
            notificationService.createNotification(
                    userId,
                    NotificationType.BOOKING_APPROVED,
                    "Yêu cầu đặt phòng được duyệt",
                    "Phòng " + event.roomCode() + " (" + timeRange + ") đã được duyệt cho nhóm của bạn.",
                    "/bookings"
            );
        }
    }

    @EventListener
    public void onBookingRejected(BookingRejectedEvent event) {
        if (event.requestedByUserId() == null) {
            return;
        }
        String reasonPart = (event.reason() != null && !event.reason().isBlank())
                ? " Lý do: " + event.reason()
                : "";
        notificationService.createNotification(
                event.requestedByUserId(),
                NotificationType.BOOKING_REJECTED,
                "Yêu cầu đặt phòng bị từ chối",
                "Yêu cầu đặt phòng " + event.roomCode() + " (" + formatTimeRange(event.startTime(), event.endTime())
                        + ") đã bị từ chối." + reasonPart,
                "/bookings"
        );
    }

    @EventListener
    public void onBookingCancelled(BookingCancelledEvent event) {
        List<Long> recipients = groupService.getMemberUserIds(event.groupId());
        if (recipients.isEmpty() && event.cancelledByUserId() != null) {
            recipients = List.of(event.cancelledByUserId());
        }
        String timeRange = formatTimeRange(event.startTime(), event.endTime());
        for (Long userId : recipients) {
            notificationService.createNotification(
                    userId,
                    NotificationType.BOOKING_CANCELLED,
                    "Lịch đặt phòng đã hủy",
                    "Lịch đặt phòng " + event.roomCode() + " (" + timeRange + ") của nhóm đã bị hủy.",
                    "/bookings"
            );
        }
    }

    @EventListener
    public void onBookingNoShow(BookingNoShowEvent event) {
        List<Long> recipients = groupService.getMemberUserIds(event.groupId());
        if (recipients.isEmpty() && event.requestedByUserId() != null) {
            recipients = List.of(event.requestedByUserId());
        }
        String timeRange = formatTimeRange(event.startTime(), event.endTime());
        for (Long userId : recipients) {
            notificationService.createNotification(
                    userId,
                    NotificationType.BOOKING_NO_SHOW,
                    "Đặt phòng tự hủy do không check-in",
                    "Phòng " + event.roomCode() + " (" + timeRange + ") đã chuyển sang vắng mặt do quá giờ check-in 15 phút và bị trừ điểm uy tín.",
                    "/bookings"
            );
        }
    }

    @EventListener
    public void onSchedulePollFinalized(SchedulePollFinalizedEvent event) {
        List<Long> recipients = groupService.getMemberUserIds(event.groupId());
        String timeLabel = event.meetingDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                + " (" + event.startTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                + " - " + event.endTime().format(DateTimeFormatter.ofPattern("HH:mm")) + ")";
        for (Long userId : recipients) {
            notificationService.createNotification(
                    userId,
                    NotificationType.SCHEDULE_POLL_FINALIZED,
                    "Đã chốt lịch họp nhóm",
                    "Nhóm \"" + event.groupName() + "\" đã chốt lịch \"" + event.pollTitle() + "\": " + timeLabel + ".",
                    "/groups/" + event.groupId() + "#polls"
            );
        }
    }

    private String formatTimeRange(java.time.LocalDateTime start, java.time.LocalDateTime end) {
        if (start == null || end == null) {
            return "";
        }
        return start.format(TIME_FMT) + " - " + end.format(DateTimeFormatter.ofPattern("HH:mm"));
    }
}
