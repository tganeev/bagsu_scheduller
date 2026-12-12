package com.wol.backend.repository;

import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.EducationForm;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AcademicCalendarRepository extends JpaRepository<AcademicCalendar, UUID> {
    List<AcademicCalendar> findByAcademicYearAndCourseAndEducationFormOrderByDirectionCodeAscSemesterAsc(
            String academicYear, Integer course, EducationForm educationForm);

    List<AcademicCalendar> findByAcademicYearAndCourseOrderByDirectionCodeAscSemesterAsc(
            String academicYear, Integer course);

    List<AcademicCalendar> findAllByOrderByAcademicYearDescCourseAscDirectionCodeAscSemesterAsc();

    Optional<AcademicCalendar> findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
            String academicYear, Integer course, Integer semester, EducationForm educationForm, String directionCode);

    Optional<AcademicCalendar> findFirstByAcademicYearAndCourseAndSemesterAndEducationFormOrderByDirectionCodeAsc(
            String academicYear, Integer course, Integer semester, EducationForm educationForm);

    List<AcademicCalendar> findByAcademicYearAndCourseAndSemesterOrderByDirectionCodeAsc(
            String academicYear, Integer course, Integer semester);
}
