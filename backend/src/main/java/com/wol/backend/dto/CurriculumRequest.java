package com.wol.backend.dto;

import java.util.UUID;

public record CurriculumRequest(
        UUID groupId,
        UUID subjectId,
        Integer totalHours,
        Integer lectureHours,
        Integer practiceHours
) {}
