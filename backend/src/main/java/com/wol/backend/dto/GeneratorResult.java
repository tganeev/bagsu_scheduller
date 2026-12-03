package com.wol.backend.dto;

import java.util.List;

public record GeneratorResult(
        int generatedCount,
        int conflictsCount,
        int unplacedCount,
        List<String> unplaced,
        String message
) {}
