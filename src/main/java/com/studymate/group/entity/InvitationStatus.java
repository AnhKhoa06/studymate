package com.studymate.group.entity;

public enum InvitationStatus {
    PENDING("Chờ phản hồi"),
    ACCEPTED("Đã chấp nhận"),
    DECLINED("Đã từ chối");

    private final String displayName;

    InvitationStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
