package com.wol.backend.dto;

import java.util.List;

public record PublicScheduleSettingsDto(
        String defaultView,
        String defaultLevel,
        String defaultForm,
        String defaultFaculty,
        Boolean botApiEnabled,
        List<ButtonSetting> buttons
) {
    public record ButtonSetting(
            String key,
            String label,
            String view,
            String level,
            String form,
            String faculty
    ) {}
}
