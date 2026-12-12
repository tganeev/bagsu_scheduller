package com.wol.backend.dto.calendar;

import com.wol.backend.entity.CalendarPeriodType;

import java.time.LocalDate;

public record CalendarPeriodRequest(
        CalendarPeriodType type,
        LocalDate startDate,
        LocalDate endDate
) {
}
