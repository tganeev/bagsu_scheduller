package com.wol.backend.dto.groups;

import java.util.List;
import java.util.UUID;

public final class GroupCurriculumResponse {

    private GroupCurriculumResponse() {
    }

    public record Hours(
            int total,
            int lecture,
            int practice,
            int selfStudy,
            int control
    ) {
    }

    public record Row(
            UUID id,
            String index,
            String subjectName,
            String department,
            int semester,
            String moduleType,
            int credits,
            String assessmentForm,
            Hours norm,
            Hours plan,
            Hours fact,
            int executionPercent
    ) {
    }

    public record Curriculum(List<Row> items) {
    }
}
