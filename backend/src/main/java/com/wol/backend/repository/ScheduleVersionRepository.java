package com.wol.backend.repository;

import com.wol.backend.entity.ScheduleVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScheduleVersionRepository extends JpaRepository<ScheduleVersion, UUID> {

    List<ScheduleVersion> findAllByOrderByCreatedAtDesc();

    Optional<ScheduleVersion> findFirstByIsActiveTrueOrderByCreatedAtDesc();

    Optional<ScheduleVersion> findFirstByOrderByCreatedAtDesc();

    @Query("SELECT COALESCE(MAX(v.versionNumber), 0) FROM ScheduleVersion v " +
            "WHERE v.periodStart = :periodStart AND v.periodEnd = :periodEnd")
    int maxVersionNumberForPeriod(@Param("periodStart") LocalDate periodStart,
                                  @Param("periodEnd") LocalDate periodEnd);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ScheduleVersion v SET v.isActive = false, v.status = com.wol.backend.entity.ScheduleStatus.DRAFT WHERE v.id <> :versionId")
    int deactivateOthers(@Param("versionId") UUID versionId);
}
