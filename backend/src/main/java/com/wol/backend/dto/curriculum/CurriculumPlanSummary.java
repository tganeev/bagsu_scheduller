package com.wol.backend.dto.curriculum;

import java.util.UUID;

public record CurriculumPlanSummary(
        UUID id,
        String directionCode,
        String directionName,
        String profile,
        String educationForm,
        Integer year,
        Integer totalCredits,
        int itemCount,
        int credits,
        int totalHours,
        int lectureHours,
        int practiceHours,
        int selfStudyHours
) {
}
