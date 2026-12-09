package com.wol.backend.dto.curriculum;

import java.util.List;

public record CurriculumPlanRequest(
        String directionCode,
        String directionName,
        String profile,
        String educationForm,
        String level,
        Integer year,
        Integer totalCredits,
        List<CurriculumPlanItemRequest> items
) {
}
