package com.wol.backend.dto.graph;

import java.util.List;
import java.util.UUID;

public record JointLectureCandidate(
        String key,
        String label,
        String subjectName,
        String teacherName,
        String roomName,
        String date,
        Integer pairNumber,
        String time,
        List<UUID> entryIds,
        List<String> groupNames
) {
}
