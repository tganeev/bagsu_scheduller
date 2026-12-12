package com.wol.backend.dto.calendar;

import com.wol.backend.entity.EducationForm;

import java.time.LocalDate;
import java.util.List;

public record CalendarInfoResponse(
        boolean allowed,
        String message,
        Integer studyWeeks,
        int teacherNorm,
        int taskCount,
        int teacherCount,
        int roomCount,
        List<CalendarInfoItem> calendars
) {
    public record CalendarInfoItem(
            String directionCode,
            Integer course,
            Integer semester,
            EducationForm educationForm,
            Integer studyWeeks,
            LocalDate theoryStart,
            LocalDate theoryEnd,
            boolean hasTheoryInPeriod,
            String blockedReason
    ) {
    }
}
