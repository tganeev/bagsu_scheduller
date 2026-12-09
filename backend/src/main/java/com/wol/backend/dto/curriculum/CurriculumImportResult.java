package com.wol.backend.dto.curriculum;

import java.util.List;

public record CurriculumImportResult(
        CurriculumPlanDetail plan,
        int importedItems,
        int semestersFound,
        List<String> ignoredSheets,
        List<String> warnings
) {
}
