package com.wol.backend.dto;

import com.wol.backend.entity.ScheduleStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ScheduleVersionResponse(
        UUID id,
        Integer versionNumber,
        String name,
        OffsetDateTime createdAt,
        ScheduleStatus status,
        boolean isActive,
        LocalDate periodStart,
        LocalDate periodEnd,
        long entriesCount,
        boolean hasReport
) {
}
