package com.wol.backend.repository;

import com.wol.backend.entity.CurriculumEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CurriculumRepository extends JpaRepository<CurriculumEntry, UUID> {

    List<CurriculumEntry> findByGroupIdOrderBySubjectNameAsc(UUID groupId);

    Optional<CurriculumEntry> findByGroupIdAndSubjectId(UUID groupId, UUID subjectId);

    @org.springframework.data.jpa.repository.Query("SELECT c FROM CurriculumEntry c JOIN FETCH c.group JOIN FETCH c.subject WHERE c.group.faculty = :faculty")
    List<CurriculumEntry> findByGroupFaculty(@org.springframework.data.repository.query.Param("faculty") String faculty);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("DELETE FROM CurriculumEntry c WHERE c.group.curriculumPlan IS NOT NULL")
    int deleteLegacyEntriesForGroupsWithAssignedPlan();

    void deleteByGroupId(UUID groupId);
}
