package com.wol.backend.entity;

public enum SystemSection {
    DASHBOARD("Дашборд"),
    TEACHERS("Преподаватели"),
    GROUPS("Группы"),
    SUBJECTS("Дисциплины"),
    ROOMS("Аудитории"),
    TIME_SLOTS("Временные слоты"),
    CURRICULUM("Учебные планы"),
    ACADEMIC_CALENDAR("График учебного процесса"),
    WORKLOAD("Нагрузка"),
    GENERATOR("Генератор расписания"),
    AI_ASSISTANT("AI Ассистент"),
    SCHEDULE_BUILDER("Конструктор расписания"),
    VERSION_MANAGEMENT("Управление версиями"),
    CONDUCTED_CONTROL("Управление проведением занятий"),
    SCHEDULE_GRAPH("Визуализация графа расписания"),
    SETTINGS("Настройки"),
    TEACHER_DASHBOARD("Кабинет преподавателя");

    private final String label;

    SystemSection(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
