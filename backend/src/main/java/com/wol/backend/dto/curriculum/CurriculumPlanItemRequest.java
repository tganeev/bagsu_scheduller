package com.wol.backend.dto.curriculum;

public record CurriculumPlanItemRequest(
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
