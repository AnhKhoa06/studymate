package com.studymate.room.dto;

import java.util.List;

public record RoomImportResultDto(
        int totalRows,
        int roomsAdded,
        int roomsUpdated,
        int skippedRows,
        List<String> errors
) {
}