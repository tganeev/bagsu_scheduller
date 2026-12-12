package com.wol.backend.dto.calendar;

import java.time.LocalDate;
import java.util.List;

public record AcademicCalendarRequest(
        String academicYear,
        Integer course,
        String directionCode,
        Integer semester,
        LocalDate startDate,
        LocalDate endDate,
        List<CalendarPeriodRequest> periods
) {
}
