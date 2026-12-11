package com.wol.backend.dto;

import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;

import java.time.LocalDate;
import java.util.UUID;

public record ScheduleEntryResponse(
        UUID id,
        LocalDate date,
        TimeSlot timeSlot,
        Group group,
        Subject subject,
        Teacher teacher,
        Room room,
        LessonType lessonType,
        ScheduleStatus status,
        UUID versionId
) {}
