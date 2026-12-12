package com.wol.backend.dto.graph;

import java.util.List;
import java.util.UUID;

public record ScheduleGraphResponse(
        UUID versionId,
        String versionName,
        String versionStatus,
        List<ScheduleGraphNode> nodes,
        List<ScheduleGraphEdge> edges,
        List<ScheduleGraphConflictHub> conflictHubs,
        List<ScheduleGraphConflictHub> conflictHub
) {
}
