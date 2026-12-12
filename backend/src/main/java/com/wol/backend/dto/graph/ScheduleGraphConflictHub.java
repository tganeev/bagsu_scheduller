package com.wol.backend.dto.graph;

import java.util.List;

public record ScheduleGraphConflictHub(
        String id,
        String label,
        List<String> resourceLabels,
        List<String> entryIds
) {
}
