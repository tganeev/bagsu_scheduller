package com.wol.backend.dto.calendar;

import com.wol.backend.entity.EducationForm;

import java.time.LocalDate;
import java.util.List;

public record AcademicCalendarRequest(
        String academicYear,
        Integer course,
        EducationForm educationForm,
        String directionCode,
        Integer semester,
        LocalDate startDate,
        LocalDate endDate,
        List<CalendarPeriodRequest> periods
) {
}
