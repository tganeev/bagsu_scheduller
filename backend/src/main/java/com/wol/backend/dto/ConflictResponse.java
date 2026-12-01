package com.wol.backend.dto;

import java.util.List;

public record ConflictResponse(
        boolean conflict,
        List<String> conflicts,
        String message
) {}
