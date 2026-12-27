package com.studymate.chat.entity;

public enum NotificationType {
    INVITATION_SENT("Lời mời nhóm"),
    INVITATION_ACCEPTED("Chấp nhận lời mời"),
    INVITATION_DECLINED("Từ chối lời mời"),
    MEMBER_REMOVED("Xóa khỏi nhóm"),
    MEMBER_LEFT("Thành viên rời nhóm"),
    BOOKING_APPROVED("Duyệt đặt phòng"),
    BOOKING_REJECTED("Từ chối đặt phòng"),
    BOOKING_CANCELLED("Hủy đặt phòng"),
    BOOKING_NO_SHOW("Vắng mặt phòng học"),
    SCHEDULE_POLL_FINALIZED("Chốt lịch họp nhóm");

    private final String displayName;

    NotificationType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
