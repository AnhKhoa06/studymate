package com.studymate.room.dto;

import java.util.List;

// applied = false nghĩa là file có lỗi nên không thay đổi gì trong hệ thống
public record ScheduleImportResultDto(
        int totalRows,
        int imported,
        boolean applied,
        List<String> errors
) {
}