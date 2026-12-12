package com.wol.backend.repository;

import com.wol.backend.entity.CalendarPeriod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CalendarPeriodRepository extends JpaRepository<CalendarPeriod, UUID> {
}
