package com.wol.backend.dto.curriculum;

import java.util.List;
import java.util.UUID;

public record CurriculumPlanDetail(
        UUID id,
        String directionCode,
        String directionName,
        String profile,
        String educationForm,
        Integer year,
        Integer totalCredits,
        List<CurriculumPlanItemDto> items
) {
}
