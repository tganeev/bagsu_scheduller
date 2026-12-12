package com.wol.backend.entity;

import java.util.Locale;

public enum EducationForm {
    FULL_TIME("Очная"),
    PART_TIME("Заочная"),
    EVENING("Очно-заочная");

    private final String label;

    EducationForm(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static EducationForm fromLabel(String value) {
        if (value == null || value.isBlank()) return FULL_TIME;
        String normalized = value.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (normalized.contains("заоч") && !normalized.contains("очно-заоч") && !normalized.contains("очно заоч")) {
            return PART_TIME;
        }
        if (normalized.contains("очно-заоч") || normalized.contains("очно заоч") || normalized.contains("вечер")) {
            return EVENING;
        }
        return FULL_TIME;
    }
}
