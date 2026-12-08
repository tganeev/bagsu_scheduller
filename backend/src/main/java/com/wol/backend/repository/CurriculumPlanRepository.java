package com.wol.backend.repository;

import com.wol.backend.entity.CurriculumPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CurriculumPlanRepository extends JpaRepository<CurriculumPlan, UUID> {

    List<CurriculumPlan> findAllByOrderByYearDescDirectionCodeAsc();

    Optional<CurriculumPlan> findByDirectionCodeAndDirectionNameAndProfileAndYear(
            String directionCode, String directionName, String profile, Integer year);
}
