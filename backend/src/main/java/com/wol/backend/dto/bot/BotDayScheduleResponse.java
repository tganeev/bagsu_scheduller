package com.wol.backend.dto.bot;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Расписание на день")
public record BotDayScheduleResponse(
        @Schema(description = "Дата", example = "2026-12-14")
        LocalDate date,
        @Schema(description = "День недели", example = "Понедельник")
        String dayOfWeek,
        @Schema(description = "Группа", example = "ОГБ-11-3")
        String group,
        @Schema(description = "Преподаватель", example = "Кондратьев Д.В.")
        String teacher,
        List<BotLessonResponse> lessons
) {
}
