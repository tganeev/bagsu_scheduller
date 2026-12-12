package com.wol.backend.config;

import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.CalendarPeriod;
import com.wol.backend.entity.CalendarPeriodType;
import com.wol.backend.entity.EducationForm;
import com.wol.backend.repository.AcademicCalendarRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@Order(3)
public class AcademicCalendarInitializer implements ApplicationRunner {

    private static final String ACADEMIC_YEAR = "2026/2027";
    private static final List<String> DIRECTION_CODES = List.of(
            "", "38.03.04", "38.04.04", "38.03.01", "38.04.01", "40.03.01", "40.04.01"
    );

    private final AcademicCalendarRepository academicCalendarRepository;
    private final JdbcTemplate jdbcTemplate;

    public AcademicCalendarInitializer(AcademicCalendarRepository academicCalendarRepository,
                                       JdbcTemplate jdbcTemplate) {
        this.academicCalendarRepository = academicCalendarRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        dropLegacyUniqueConstraint();
        jdbcTemplate.update("UPDATE academic_calendars SET education_form = 'FULL_TIME' WHERE education_form IS NULL");

        Set<String> existing = new HashSet<>();
        for (AcademicCalendar calendar : academicCalendarRepository.findAll()) {
            if (!isValid(calendar)) {
                calendar.clearPeriods();
                if (calendar.getSemester() != null && calendar.getSemester() == 1) {
                    addFirstSemesterPeriods(calendar);
                } else {
                    addSecondSemesterPeriods(calendar);
                }
                if (calendar.getSemester() != null && calendar.getSemester() == 1) {
                    calendar.setStartDate(LocalDate.of(2026, 9, 1));
                    calendar.setEndDate(LocalDate.of(2027, 2, 7));
                } else {
                    calendar.setStartDate(LocalDate.of(2027, 2, 8));
                    calendar.setEndDate(LocalDate.of(2027, 8, 31));
                }
                academicCalendarRepository.save(calendar);
            }
            existing.add(key(calendar.getAcademicYear(), calendar.getCourse(),
                    calendar.getDirectionCode(), calendar.getSemester(), calendar.getEducationForm()));
        }
        for (EducationForm educationForm : EducationForm.values()) {
            for (String directionCode : DIRECTION_CODES) {
                for (int course = 1; course <= 4; course++) {
                    for (int semester = 1; semester <= 2; semester++) {
                        String key = key(ACADEMIC_YEAR, course, directionCode, semester, educationForm);
                        if (existing.contains(key)) continue;
                        AcademicCalendar calendar = semester == 1
                                ? firstSemester(directionCode, course, educationForm)
                                : secondSemester(directionCode, course, educationForm);
                        academicCalendarRepository.save(calendar);
                        existing.add(key);
                    }
                }
            }
        }
    }

    private void dropLegacyUniqueConstraint() {
        jdbcTemplate.execute("ALTER TABLE academic_calendars DROP CONSTRAINT IF EXISTS uk_academic_calendar");
    }

    private String key(String academicYear, Integer course, String directionCode, Integer semester,
                       EducationForm educationForm) {
        return academicYear + "|" + course + "|" + (directionCode == null ? "" : directionCode)
                + "|" + semester + "|" + (educationForm == null ? EducationForm.FULL_TIME : educationForm);
    }

    private AcademicCalendar firstSemester(String directionCode, int course, EducationForm educationForm) {
        AcademicCalendar calendar = base(directionCode, course, 1, educationForm,
                LocalDate.of(2026, 9, 1), LocalDate.of(2027, 2, 7));
        addFirstSemesterPeriods(calendar);
        return calendar;
    }

    private AcademicCalendar secondSemester(String directionCode, int course, EducationForm educationForm) {
        AcademicCalendar calendar = base(directionCode, course, 2, educationForm,
                LocalDate.of(2027, 2, 8), LocalDate.of(2027, 8, 31));
        addSecondSemesterPeriods(calendar);
        return calendar;
    }

    private void addFirstSemesterPeriods(AcademicCalendar calendar) {
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 3));
        add(calendar, CalendarPeriodType.HOLIDAY_DAY, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 4));
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 12, 20));
        add(calendar, CalendarPeriodType.SESSION, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31));
        add(calendar, CalendarPeriodType.HOLIDAY, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 7));
    }

    private void addSecondSemesterPeriods(AcademicCalendar calendar) {
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2027, 2, 8), LocalDate.of(2027, 4, 30));
        add(calendar, CalendarPeriodType.HOLIDAY_DAY, LocalDate.of(2027, 5, 1), LocalDate.of(2027, 5, 1));
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2027, 5, 2), LocalDate.of(2027, 5, 8));
        add(calendar, CalendarPeriodType.HOLIDAY_DAY, LocalDate.of(2027, 5, 9), LocalDate.of(2027, 5, 9));
        add(calendar, CalendarPeriodType.THEORY, LocalDate.of(2027, 5, 10), LocalDate.of(2027, 5, 31));
        add(calendar, CalendarPeriodType.SESSION, LocalDate.of(2027, 6, 1), LocalDate.of(2027, 6, 25));
        add(calendar, CalendarPeriodType.PRACTICE, LocalDate.of(2027, 6, 26), LocalDate.of(2027, 7, 15));
        add(calendar, CalendarPeriodType.HOLIDAY, LocalDate.of(2027, 7, 16), LocalDate.of(2027, 8, 31));
    }

    private boolean isValid(AcademicCalendar calendar) {
        if (calendar.getStartDate() == null || calendar.getEndDate() == null) return false;
        List<CalendarPeriod> periods = calendar.getPeriods().stream()
                .filter(period -> period.getStartDate() != null && period.getEndDate() != null)
                .sorted((left, right) -> left.getStartDate().compareTo(right.getStartDate()))
                .toList();
        if (periods.isEmpty()) return false;
        LocalDate cursor = calendar.getStartDate();
        for (CalendarPeriod period : periods) {
            if (period.getStartDate().isAfter(cursor)) return false;
            if (period.getStartDate().isBefore(cursor)) return false;
            cursor = period.getEndDate().plusDays(1);
        }
        return !cursor.isBefore(calendar.getEndDate().plusDays(1));
    }

    private AcademicCalendar base(String directionCode, int course, int semester, EducationForm educationForm,
                                  LocalDate start, LocalDate end) {
        AcademicCalendar calendar = new AcademicCalendar();
        calendar.setAcademicYear(ACADEMIC_YEAR);
        calendar.setCourse(course);
        calendar.setEducationForm(educationForm);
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
