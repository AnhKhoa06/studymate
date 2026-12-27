package com.studymate.group.entity;

public enum PollStatus {
    OPEN("Đang mở"),
    CLOSED("Đã chốt lịch");

    private final String displayName;

    PollStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
