package com.wol.backend.config;

import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.CalendarPeriod;
import com.wol.backend.entity.CalendarPeriodType;
import com.wol.backend.repository.AcademicCalendarRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Component
@Order(3)
public class AcademicCalendarInitializer implements ApplicationRunner {

    private static final String ACADEMIC_YEAR = "2026/2027";
    private static final List<String> DIRECTION_CODES = List.of(
            "", "38.03.04", "38.04.04", "38.03.01", "38.04.01", "40.03.01", "40.04.01"
    );

    private final AcademicCalendarRepository academicCalendarRepository;

    public AcademicCalendarInitializer(AcademicCalendarRepository academicCalendarRepository) {
        this.academicCalendarRepository = academicCalendarRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (academicCalendarRepository.count() > 0) {
            return;
        }
        for (String directionCode : DIRECTION_CODES) {
            for (int course = 1; course <= 4; course++) {
                academicCalendarRepository.save(firstSemester(directionCode, course));
                academicCalendarRepository.save(secondSemester(directionCode, course));
            }
        }
    }

    private AcademicCalendar firstSemester(String directionCode, int course) {
        AcademicCalendar calendar = base(directionCode, course, 1,
                LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 25));
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 12, 20));
        add(calendar, CalendarPeriodType.SESSION, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31));
        add(calendar, CalendarPeriodType.HOLIDAY, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 10));
        add(calendar, CalendarPeriodType.HOLIDAY_DAY, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 4));
        return calendar;
    }

    private AcademicCalendar secondSemester(String directionCode, int course) {
        AcademicCalendar calendar = base(directionCode, course, 2,
                LocalDate.of(2027, 2, 7), LocalDate.of(2027, 8, 31));
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2027, 2, 8), LocalDate.of(2027, 5, 31));
        add(calendar, CalendarPeriodType.SESSION, LocalDate.of(2027, 6, 1), LocalDate.of(2027, 6, 25));
        add(calendar, CalendarPeriodType.PRACTICE, LocalDate.of(2027, 6, 26), LocalDate.of(2027, 7, 15));
        add(calendar, CalendarPeriodType.HOLIDAY, LocalDate.of(2027, 7, 16), LocalDate.of(2027, 8, 31));
        add(calendar, CalendarPeriodType.HOLIDAY_DAY, LocalDate.of(2027, 5, 1), LocalDate.of(2027, 5, 1));
        add(calendar, CalendarPeriodType.HOLIDAY_DAY, LocalDate.of(2027, 5, 9), LocalDate.of(2027, 5, 9));
        return calendar;
    }

    private AcademicCalendar base(String directionCode, int course, int semester, LocalDate start, LocalDate end) {
        AcademicCalendar calendar = new AcademicCalendar();
        calendar.setAcademicYear(ACADEMIC_YEAR);
        calendar.setCourse(course);
        calendar.setDirectionCode(directionCode);
        calendar.setSemester(semester);
        calendar.setStartDate(start);
        calendar.setEndDate(end);
        return calendar;
    }

    private void add(AcademicCalendar calendar, CalendarPeriodType type, LocalDate start, LocalDate end) {
        CalendarPeriod period = new CalendarPeriod();
        period.setType(type);
        period.setStartDate(start);
        period.setEndDate(end);
        calendar.addPeriod(period);
    }
}
