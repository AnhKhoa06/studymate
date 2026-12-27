package com.studymate.group.entity;

public enum TaskSourceType {
    MANUAL("Tạo thủ công"),
    AI_SUMMARY("Từ AI tóm tắt chat");

    private final String displayName;

    TaskSourceType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
