package com.wol.backend.dto;

import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleStatus;

import java.time.LocalDate;
import java.util.UUID;

public record ScheduleEntryRequest(
        LocalDate date,
        UUID timeSlotId,
        UUID groupId,
        UUID subjectId,
        UUID teacherId,
        UUID roomId,
        LessonType lessonType,
        ScheduleStatus status,
        UUID versionId
) {}
