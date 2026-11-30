package com.studymate.user.dto;

import java.util.List;

public record CatalogImportResultDto(
        int totalRows,
        int facultiesAdded,
        int subjectsAdded,
        int subjectsUpdated,
        int skippedRows,
        List<String> errors
) {
}
