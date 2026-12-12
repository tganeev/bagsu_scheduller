package com.wol.backend.dto.graph;

public record ScheduleGraphEdge(
        String id,
        String from,
        String to,
        String type,
        String label
) {
}
