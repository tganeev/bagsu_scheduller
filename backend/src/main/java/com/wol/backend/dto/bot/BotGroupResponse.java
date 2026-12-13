package com.wol.backend.dto.bot;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Группа для меню выбора в чат-боте")
public record BotGroupResponse(
        @Schema(description = "Идентификатор группы", example = "3f3a9d8e-2b1c-4d5e-8f90-123456789abc")
        String id,
        @Schema(description = "Название группы", example = "ОГБ-11-3")
        String name,
        @Schema(description = "Курс", example = "1")
        Integer course,
        @Schema(description = "Форма обучения", example = "Очная")
        String form
) {
}
