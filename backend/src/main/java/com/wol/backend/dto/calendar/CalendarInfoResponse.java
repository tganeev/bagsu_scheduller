package com.wol.backend.dto.calendar;

import java.time.LocalDate;
import java.util.List;

public record CalendarInfoResponse(
        boolean allowed,
        String message,
        Integer studyWeeks,
        int teacherNorm,
        List<CalendarInfoItem> calendars
) {
    public record CalendarInfoItem(
            String directionCode,
            Integer course,
            Integer semester,
            Integer studyWeeks,
            LocalDate theoryStart,
            LocalDate theoryEnd,
            boolean hasTheoryInPeriod,
            String blockedReason
    ) {
    }
}
