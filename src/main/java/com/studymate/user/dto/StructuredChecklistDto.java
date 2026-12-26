package com.studymate.user.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Hợp đồng checklist có cấu trúc dùng chung cho module user và module group/chat (Huy).
 */
public record StructuredChecklistDto(
        String groupName,
        List<String> items,
        String rawMarkdown,
        boolean fallbackUsed,
        boolean rateLimited,
        LocalDateTime createdAt
) {
}
