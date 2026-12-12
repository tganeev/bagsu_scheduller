package com.wol.backend.dto.graph;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ScheduleGraphNode(
        UUID id,
        String label,
        String status,
        UUID groupId,
        UUID teacherId,
        String groupName,
        String subjectName,
        String teacherName,
        String roomName,
        LocalDate date,
        Integer pairNumber,
        String time,
        String lessonType,
        boolean conducted,
        List<String> conflicts
) {
}
