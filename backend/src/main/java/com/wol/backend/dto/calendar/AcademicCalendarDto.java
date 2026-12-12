package com.wol.backend.dto.calendar;

import com.wol.backend.entity.EducationForm;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AcademicCalendarDto(
        UUID id,
        String academicYear,
        Integer course,
        EducationForm educationForm,
        String directionCode,
        Integer semester,
        LocalDate startDate,
        LocalDate endDate,
        int studyWeeks,
        List<CalendarPeriodDto> periods
) {
}
