package com.wol.backend.repository;

import com.wol.backend.entity.AcademicCalendar;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AcademicCalendarRepository extends JpaRepository<AcademicCalendar, UUID> {
    List<AcademicCalendar> findByAcademicYearAndCourseOrderByDirectionCodeAscSemesterAsc(
            String academicYear, Integer course);

    List<AcademicCalendar> findAllByOrderByAcademicYearDescCourseAscDirectionCodeAscSemesterAsc();

    Optional<AcademicCalendar> findFirstByAcademicYearAndCourseAndSemesterAndDirectionCode(
            String academicYear, Integer course, Integer semester, String directionCode);

    Optional<AcademicCalendar> findFirstByAcademicYearAndCourseAndSemesterOrderByDirectionCodeAsc(
            String academicYear, Integer course, Integer semester);

    List<AcademicCalendar> findByAcademicYearAndCourseAndSemesterOrderByDirectionCodeAsc(
            String academicYear, Integer course, Integer semester);
}
