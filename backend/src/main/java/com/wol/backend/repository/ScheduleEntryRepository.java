package com.wol.backend.repository;

import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ScheduleEntryRepository extends JpaRepository<ScheduleEntry, UUID> {

    List<ScheduleEntry> findByDateAndGroupIdOrderByTimeSlotPairNumberAsc(LocalDate date, UUID groupId);

    List<ScheduleEntry> findByDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(
            LocalDate start, LocalDate end, UUID groupId);

    List<ScheduleEntry> findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
            LocalDate start, LocalDate end, UUID groupId, ScheduleStatus status);

    List<ScheduleEntry> findByDateAndTimeSlotId(LocalDate date, UUID timeSlotId);

    List<ScheduleEntry> findByDateBetween(LocalDate start, LocalDate end);

    List<ScheduleEntry> findByGroupIdAndSubjectId(UUID groupId, UUID subjectId);

    boolean existsByDateBetweenAndGroupId(LocalDate start, LocalDate end, UUID groupId);

    boolean existsByDateBetweenAndLessonType(LocalDate start, LocalDate end, LessonType lessonType);
}
