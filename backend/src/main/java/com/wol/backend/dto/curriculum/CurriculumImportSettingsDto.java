package com.wol.backend.dto.curriculum;

import java.util.List;

public record CurriculumImportSettingsDto(
        String titleSheetName,
        String planSheetName,
        List<String> ignoredSheets
) {
}
