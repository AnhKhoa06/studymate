package com.studymate.chat.dto;

import java.util.List;

public record AiChecklistPreviewResponse(
        boolean enoughData,
        String message,
        String groupName,
        int messageCount,
        List<String> items,
        boolean fallbackUsed,
        boolean rateLimited
) {
}
