package com.wol.backend.repository;

import com.wol.backend.entity.CurriculumImportSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CurriculumImportSettingsRepository extends JpaRepository<CurriculumImportSettings, Long> {
}
