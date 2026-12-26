package com.studymate.room.entity;

public enum IssueStatus {
    OPEN("Chờ xử lý"),
    RESOLVED("Đã xử lý");

    private final String displayName;

    IssueStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
