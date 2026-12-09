package com.wol.backend.repository;

import com.wol.backend.entity.PublicScheduleSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicScheduleSettingsRepository extends JpaRepository<PublicScheduleSettings, Long> {
}
