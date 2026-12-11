package com.wol.backend.repository;

import com.wol.backend.entity.ScheduleVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScheduleVersionRepository extends JpaRepository<ScheduleVersion, UUID> {

    List<ScheduleVersion> findAllByOrderByCreatedAtDesc();

    Optional<ScheduleVersion> findFirstByIsActiveTrueOrderByCreatedAtDesc();

    Optional<ScheduleVersion> findFirstByOrderByCreatedAtDesc();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ScheduleVersion v SET v.isActive = false, v.status = com.wol.backend.entity.ScheduleStatus.DRAFT WHERE v.id <> :versionId")
    int deactivateOthers(@Param("versionId") UUID versionId);
}
