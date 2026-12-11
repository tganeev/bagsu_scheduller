package com.wol.backend.dto;

import java.util.UUID;

public record WorkloadItem(
        UUID teacherId,
        String teacherName,
        String department,
        long totalPairs,
        double weeklyAverage,
        long lecturePairs,
        long practicePairs,
        long labPairs,
        int maxPairsPerWeek,
        long overloadPairs
) {}
