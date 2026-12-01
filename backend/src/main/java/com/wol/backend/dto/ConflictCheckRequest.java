package com.wol.backend.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ConflictCheckRequest(
        LocalDate date,
        UUID timeSlotId,
        UUID teacherId,
        UUID roomId,
        UUID excludeId
) {}
