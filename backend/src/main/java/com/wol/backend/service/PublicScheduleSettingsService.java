package com.wol.backend.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.wol.backend.dto.PublicScheduleSettingsDto;
import com.wol.backend.entity.PublicScheduleSettings;
import com.wol.backend.repository.PublicScheduleSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class PublicScheduleSettingsService {
    private static final Long SETTINGS_ID = 1L;
    private static final Set<String> VIEWS = Set.of("group", "flow", "faculty");
    private static final Set<String> LEVELS = Set.of("", "BACHELOR", "MASTER");
    private static final Set<String> FORMS = Set.of("", "Очная", "Заочная", "Очно-заочная");

    private static final List<PublicScheduleSettingsDto.ButtonSetting> DEFAULT_BUTTONS = List.of(
            btn("gmu-bachelor-fulltime", "ГМУ · Бакалавриат · Очная", "faculty", "BACHELOR", "Очная", "Факультет государственного управления"),
            btn("gmu-bachelor-extramural", "ГМУ · Бакалавриат · Заочная", "faculty", "BACHELOR", "Заочная", "Факультет государственного управления"),
            btn("gmu-bachelor-parttime", "ГМУ · Бакалавриат · Очно-заочная", "faculty", "BACHELOR", "Очно-заочная", "Факультет государственного управления"),
            btn("gmu-master-fulltime", "ГМУ · Магистратура · Очная", "faculty", "MASTER", "Очная", "Факультет государственного управления"),
            btn("gmu-master-extramural", "ГМУ · Магистратура · Заочная", "faculty", "MASTER", "Заочная", "Факультет государственного управления"),
            btn("gmu-master-parttime", "ГМУ · Магистратура · Очно-заочная", "faculty", "MASTER", "Очно-заочная", "Факультет государственного управления"),
            btn("law-bachelor-fulltime", "Юрфак · Бакалавриат · Очная", "faculty", "BACHELOR", "Очная", "Юридический факультет"),
            btn("law-bachelor-extramural", "Юрфак · Бакалавриат · Заочная", "faculty", "BACHELOR", "Заочная", "Юридический факультет"),
            btn("law-bachelor-parttime", "Юрфак · Бакалавриат · Очно-заочная", "faculty", "BACHELOR", "Очно-заочная", "Юридический факультет"),
            btn("law-master-fulltime", "Юрфак · Магистратура · Очная", "faculty", "MASTER", "Очная", "Юридический факультет"),
            btn("law-master-extramural", "Юрфак · Магистратура · Заочная", "faculty", "MASTER", "Заочная", "Юридический факультет"),
            btn("law-master-parttime", "Юрфак · Магистратура · Очно-заочная", "faculty", "MASTER", "Очно-заочная", "Юридический факультет")
    );

    private final PublicScheduleSettingsRepository repository;
    private final ObjectMapper objectMapper;

    public PublicScheduleSettingsService(PublicScheduleSettingsRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PublicScheduleSettingsDto get() {
        PublicScheduleSettings settings = repository.findById(SETTINGS_ID)
                .orElseGet(() -> repository.save(defaultSettings()));
        return toDto(settings);
    }

    @Transactional
    public PublicScheduleSettingsDto update(PublicScheduleSettingsDto request) {
        PublicScheduleSettings settings = repository.findById(SETTINGS_ID)
                .orElseGet(() -> repository.save(defaultSettings()));
        settings.setDefaultView(normalizeView(request.defaultView()));
        settings.setDefaultLevel(normalizeLevel(request.defaultLevel()));
        settings.setDefaultForm(normalizeForm(request.defaultForm()));
        settings.setDefaultFaculty(request.defaultFaculty() == null ? "" : request.defaultFaculty().trim());
        if (request.botApiEnabled() != null) {
            settings.setBotApiEnabled(request.botApiEnabled());
        }
        settings.setButtonsJson(writeButtons(normalizeButtons(request.buttons())));
        return toDto(repository.save(settings));
    }

    private PublicScheduleSettings defaultSettings() {
        PublicScheduleSettings settings = new PublicScheduleSettings();
        settings.setId(SETTINGS_ID);
        settings.setDefaultView("faculty");
        settings.setDefaultLevel("BACHELOR");
        settings.setDefaultForm("Очная");
        settings.setDefaultFaculty("");
        settings.setBotApiEnabled(Boolean.TRUE);
        settings.setButtonsJson(writeButtons(DEFAULT_BUTTONS));
        return settings;
    }

    private PublicScheduleSettingsDto toDto(PublicScheduleSettings settings) {
        return new PublicScheduleSettingsDto(
                normalizeView(settings.getDefaultView()),
                normalizeLevel(settings.getDefaultLevel()),
                normalizeForm(settings.getDefaultForm()),
                settings.getDefaultFaculty() == null ? "" : settings.getDefaultFaculty().trim(),
                settings.isBotApiEnabled(),
                readButtons(settings.getButtonsJson())
        );
    }

    private List<PublicScheduleSettingsDto.ButtonSetting> normalizeButtons(List<PublicScheduleSettingsDto.ButtonSetting> incoming) {
        Map<String, PublicScheduleSettingsDto.ButtonSetting> byKey = new LinkedHashMap<>();
        for (PublicScheduleSettingsDto.ButtonSetting def : DEFAULT_BUTTONS) {
            byKey.put(def.key(), def);
        }
        if (incoming != null) {
            for (PublicScheduleSettingsDto.ButtonSetting b : incoming) {
                if (b == null || b.key() == null) continue;
                PublicScheduleSettingsDto.ButtonSetting def = byKey.get(b.key());
                if (def == null) continue;
                byKey.put(def.key(), new PublicScheduleSettingsDto.ButtonSetting(
                        def.key(),
                        def.label(),
                        normalizeView(b.view() == null ? def.view() : b.view()),
                        normalizeLevel(b.level() == null ? def.level() : b.level()),
                        normalizeForm(b.form() == null ? def.form() : b.form()),
                        b.faculty() == null ? def.faculty() : b.faculty().trim()
                ));
            }
        }
        return new ArrayList<>(byKey.values());
    }

    private List<PublicScheduleSettingsDto.ButtonSetting> readButtons(String json) {
        if (json == null || json.isBlank()) return DEFAULT_BUTTONS;
        try {
            List<PublicScheduleSettingsDto.ButtonSetting> parsed = objectMapper.readValue(json, new TypeReference<>() {});
            return normalizeButtons(parsed);
        } catch (Exception ignored) {
            return DEFAULT_BUTTONS;
        }
    }

    private String writeButtons(List<PublicScheduleSettingsDto.ButtonSetting> buttons) {
        try {
            return objectMapper.writeValueAsString(buttons);
        } catch (Exception e) {
            return "[]";
        }
    }

    private String normalizeView(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return VIEWS.contains(v) ? v : "faculty";
    }

    private String normalizeLevel(String value) {
        String v = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        return LEVELS.contains(v) ? v : "";
    }

    private String normalizeForm(String value) {
        String v = value == null ? "" : value.trim();
        return FORMS.contains(v) ? v : "";
    }

    private static PublicScheduleSettingsDto.ButtonSetting btn(String key, String label, String view, String level, String form, String faculty) {
        return new PublicScheduleSettingsDto.ButtonSetting(key, label, view, level, form, faculty);
    }
}
