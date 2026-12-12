package com.wol.backend.service;

import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.repository.AcademicCalendarRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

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
                .findFirstByAcademicYearAndCourseAndSemesterAndDirectionCode(
                        "2026/2027", 1, 1, "38.03.04")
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
    void weeklyTailIsDistributedToFourthEighthTwelfthAndSixteenthWeeks() {
        assertThat(academicCalendarService.allocatedPairs(36, 16, 1)).isEqualTo(2);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 4)).isEqualTo(3);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 8)).isEqualTo(3);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 12)).isEqualTo(3);
        assertThat(academicCalendarService.allocatedPairs(36, 16, 16)).isEqualTo(3);
    }
}
