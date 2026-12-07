package com.wol.backend.dto;

import java.time.LocalDate;
import java.util.UUID;

public record PublishRequest(
        LocalDate weekStart,
        UUID groupId,
        String faculty,
        Integer course
) {}
