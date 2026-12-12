package com.wol.backend.dto.calendar;

import com.wol.backend.entity.CalendarPeriodType;

import java.time.LocalDate;
import java.util.UUID;

public record CalendarPeriodDto(
        UUID id,
        CalendarPeriodType type,
        LocalDate startDate,
        LocalDate endDate
) {
}
