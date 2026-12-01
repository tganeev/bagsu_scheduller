package com.wol.backend.dto;

import java.util.UUID;

public record CurriculumItem(
        UUID id,
        UUID subjectId,
        String subjectName,
        int totalHours,
        int lectureHours,
        int practiceHours,
        int actualLectureHours,
        int actualPracticeHours,
        int actualTotalHours,
        int deficitHours
) {}
