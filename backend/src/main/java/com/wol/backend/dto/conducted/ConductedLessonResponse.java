package com.wol.backend.dto.conducted;

import java.time.LocalDate;
import java.util.UUID;

public record ConductedLessonResponse(
        UUID id,
        UUID reportId,
        LocalDate date,
        Integer pairNumber,
        String startTime,
        String endTime,
        String groupName,
        String subjectName,
        String roomNumber,
        String teacherName,
        String lessonType,
        String status
) {
}
