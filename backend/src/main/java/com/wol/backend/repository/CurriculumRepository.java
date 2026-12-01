package com.wol.backend.repository;

import com.wol.backend.entity.CurriculumEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CurriculumRepository extends JpaRepository<CurriculumEntry, UUID> {

    List<CurriculumEntry> findByGroupIdOrderBySubjectNameAsc(UUID groupId);

    Optional<CurriculumEntry> findByGroupIdAndSubjectId(UUID groupId, UUID subjectId);
}
