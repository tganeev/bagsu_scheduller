package com.wol.backend.dto;

import java.time.LocalDate;

public record GeneratorRequest(
        String faculty,
        LocalDate weekStart,
        boolean avoidTeacherConflicts,
        boolean avoidRoomConflicts,
        boolean avoidGroupConflicts,
        boolean respectRoomTypes
) {}
