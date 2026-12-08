package com.wol.backend.dto.curriculum;

import java.util.UUID;

public record CurriculumPlanItemDto(
        UUID id,
        String index,
        String subjectName,
        String department,
        Integer semester,
        String moduleType,
        Integer credits,
        Integer totalHours,
        Integer lectureHours,
        Integer practiceHours,
        Integer labHours,
        Integer selfStudyHours,
        Integer controlHours,
        String assessmentForm
) {
}
