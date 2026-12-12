package com.wol.backend.service;

import com.wol.backend.dto.calendar.AcademicCalendarRequest;
import com.wol.backend.dto.calendar.CalendarPeriodRequest;
import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.CalendarPeriodType;
import com.wol.backend.entity.EducationForm;
import com.wol.backend.repository.AcademicCalendarRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class AcademicCalendarServiceTest {

    @Autowired
    private AcademicCalendarRepository academicCalendarRepository;
    @Autowired
    private AcademicCalendarService academicCalendarService;

    @Test
    void seededFirstSemesterHasSixteenTheoryWeeksAndExcludesSessionDates() {
        AcademicCalendar calendar = academicCalendarRepository
                .findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
                        "2026/2027", 1, 1, EducationForm.FULL_TIME, "38.03.04")
                .orElseThrow();

        assertThat(academicCalendarService.studyWeeks(calendar)).isEqualTo(16);
        assertThat(academicCalendarService.allowedTheoryDates(
                calendar, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 6))).isNotEmpty();
        assertThat(academicCalendarService.allowedTheoryDates(
                calendar, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31))).isEmpty();
        assertThat(academicCalendarService.blockedReason(
                calendar, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31))).isEqualTo("Сессия");
    }

    @Test
    void seededPartTimeCalendarUsesPartTimeEducationForm() {
        AcademicCalendar calendar = academicCalendarRepository
                .findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
                        "2026/2027", 1, 1, EducationForm.PART_TIME, "38.03.04")
                .orElseThrow();

        assertThat(calendar.getEducationForm()).isEqualTo(EducationForm.PART_TIME);
        assertThat(academicCalendarService.studyWeeks(calendar)).isEqualTo(16);
    }

    @Test
    void groupStudyFormLabelsMapToEducationForms() {
        assertThat(AcademicCalendarService.educationFormFor("Очная")).isEqualTo(EducationForm.FULL_TIME);
        assertThat(AcademicCalendarService.educationFormFor("Заочная")).isEqualTo(EducationForm.PART_TIME);
        assertThat(AcademicCalendarService.educationFormFor("Очно-заочная")).isEqualTo(EducationForm.EVENING);
    }

    @Test
    void rejectsOverlappingCalendarPeriods() {
        AcademicCalendar calendar = academicCalendarRepository
                .findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
                        "2026/2027", 1, 1, EducationForm.FULL_TIME, "38.03.04")
                .orElseThrow();
        AcademicCalendarRequest request = new AcademicCalendarRequest(
                "2026/2027", 1, EducationForm.FULL_TIME, "38.03.04", 1,
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10),
                List.of(
                        new CalendarPeriodRequest(CalendarPeriodType.THEORY,
                                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5)),
                        new CalendarPeriodRequest(CalendarPeriodType.SESSION,
                                LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 10))
                ));

        assertThatThrownBy(() -> academicCalendarService.update(calendar.getId(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("пересекаются");
    }

    @Test
    void rejectsCalendarPeriodsWithGaps() {
        AcademicCalendar calendar = academicCalendarRepository
                .findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
                        "2026/2027", 1, 1, EducationForm.FULL_TIME, "38.03.04")
                .orElseThrow();
        AcademicCalendarRequest request = new AcademicCalendarRequest(
                "2026/2027", 1, EducationForm.FULL_TIME, "38.03.04", 1,
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10),
                List.of(
                        new CalendarPeriodRequest(CalendarPeriodType.THEORY,
                                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 3)),
                        new CalendarPeriodRequest(CalendarPeriodType.SESSION,
                                LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 10))
                ));

        assertThatThrownBy(() -> academicCalendarService.update(calendar.getId(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("незаполненные дни");
    }

    @Test
    void weeklyTailIsDistributedToFourthEighthTwelfthAndSixteenthWeeks() {
        assertThat(academicCalendarService.allocatedPairs(36, 16, 1)).isEqualTo(2);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 4)).isEqualTo(3);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 8)).isEqualTo(3);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 12)).isEqualTo(3);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 16)).isEqualTo(3);
    }
}
