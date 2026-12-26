package com.studymate.user.dto;

public enum AssistantIntent {
    ROOM_SEARCH("Tìm phòng học trống"),
    MY_SCHEDULE("Lịch học nhóm của bạn"),
    PARTNER_FIND("Tìm bạn học phù hợp"),
    GROUP_CHECKLIST("Tóm tắt chat thành checklist"),
    STUDY_PLAN("Lập kế hoạch học tập"),
    OUT_OF_SCOPE("Ngoài phạm vi StudyMate");

    private final String label;

    AssistantIntent(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
