package com.wol.backend.repository;

import com.wol.backend.entity.TimeSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimeSlotRepository extends JpaRepository<TimeSlot, UUID> {
    Optional<TimeSlot> findByPairNumber(Integer pairNumber);

    List<TimeSlot> findAllByOrderByPairNumberAsc();
}
