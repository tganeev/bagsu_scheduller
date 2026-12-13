package com.wol.backend.dto.bot;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Пара в расписании")
public record BotLessonResponse(
        @Schema(description = "Номер пары", example = "1")
        int pairNumber,
        @Schema(description = "Время пары", example = "08:30-10:00")
        String time,
        @Schema(description = "Дисциплина", example = "Математика")
        String subject,
        @Schema(description = "Преподаватель", example = "Кондратьев Д.В.")
        String teacher,
        @Schema(description = "Аудитория", example = "415")
        String room,
        @Schema(description = "Тип занятия", example = "ПЗ")
        String type,
        @Schema(description = "Группа (для расписания преподавателя)", example = "ОГБ-11-3")
        String group
) {
}
