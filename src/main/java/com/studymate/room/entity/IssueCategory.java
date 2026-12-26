package com.studymate.room.entity;

public enum IssueCategory {
    PROJECTOR("Máy chiếu / Màn hình"),
    AIR_CONDITIONER("Điều hòa / Quạt"),
    WHITEBOARD("Bảng trắng / Bút"),
    ELECTRICITY("Ổ cắm / Đèn điện"),
    CLEANLINESS("Vệ sinh / Bàn ghế"),
    OTHER("Sự cố khác");

    private final String displayName;

    IssueCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
