package com.wol.backend.dto.groups;

import java.util.List;
import java.util.UUID;

public final class GroupProgressResponse {

    private GroupProgressResponse() {
    }

    public record Period(
            int plannedHours,
            int actualHours,
            int totalPlanHours,
            int plannedPercent,
            int actualPercent,
            int executionPercent
    ) {
    }

    public record Summary(
            UUID id,
            String name,
            String faculty,
            Integer course,
            String studyForm,
            String educationLevel,
            UUID curriculumPlanId,
            String planCode,
            String planName,
            String planProfile,
            String planEducationForm,
            Integer planYear,
            int currentSemester,
            Period week,
            Period semester,
            Period year,
            Period total,
            boolean canPromote
    ) {
    }

    public record Item(
            UUID id,
            String index,
            String subjectName,
            String department,
            int semester,
            String moduleType,
            int credits,
            int totalHours,
            int lectureHours,
            int practiceHours,
            int labHours,
            int selfStudyHours,
            int controlHours,
            String assessmentForm,
            int plannedHours,
            int actualHours,
            int plannedPercent,
            int actualPercent,
            int executionPercent
    ) {
    }

    public record Detail(
            UUID id,
            String name,
            String faculty,
            Integer course,
            String studyForm,
            String educationLevel,
            UUID curriculumPlanId,
            String planCode,
            String planName,
            String planProfile,
            String planEducationForm,
            Integer planYear,
            int currentSemester,
            Period week,
            Period semester,
            Period year,
            Period total,
            boolean canPromote,
            List<Item> items
    ) {
    }

    public record UpsertRequest(
            String name,
            String faculty,
            Integer course,
            String studyForm,
            String educationLevel,
            UUID curriculumPlanId
    ) {
    }
}
