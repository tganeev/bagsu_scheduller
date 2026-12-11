package com.wol.backend.repository;

import com.wol.backend.entity.TeacherReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TeacherReportRepository extends JpaRepository<TeacherReport, UUID> {

    List<TeacherReport> findByScheduleEntryGroupIdAndConductedTrue(UUID groupId);

    List<TeacherReport> findByScheduleEntryIdIn(Collection<UUID> scheduleEntryIds);

    Optional<TeacherReport> findFirstByScheduleEntryId(UUID scheduleEntryId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM TeacherReport r WHERE r.scheduleEntry.id IN :scheduleEntryIds")
    void deleteByScheduleEntryIdIn(@Param("scheduleEntryIds") Collection<UUID> scheduleEntryIds);
}
