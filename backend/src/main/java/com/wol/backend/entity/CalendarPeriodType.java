package com.wol.backend.entity;

public enum CalendarPeriodType {
    THEORY("Теория"),
    SESSION("Сессия"),
    PRACTICE("Практика"),
    HOLIDAY("Каникулы"),
    HOLIDAY_DAY("Праздничный день");

    private final String label;

    CalendarPeriodType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
