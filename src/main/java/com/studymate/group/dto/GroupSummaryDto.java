package com.studymate.group.dto;

// Thong tin tom tat nhom — dung de Khang goi GroupService.findById()
// va lam nen tang cho cac buoc sau
public record GroupSummaryDto(
        Long id,
        String name,
        String subjectCode,
        String subjectName,
        int maxMembers,
        int currentMemberCount,
        Long leaderId
) {
}
