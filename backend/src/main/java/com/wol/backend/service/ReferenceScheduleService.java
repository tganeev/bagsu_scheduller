package com.wol.backend.service;

import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Teacher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ReferenceScheduleService {

    public static final String DEFAULT_TEACHER = "Не назначен";
    public static final String DEFAULT_ROOM = "—";

    public record ReferenceRecord(LocalDate date,
                                  Integer timeSlot,
                                  String group,
                                  String subject,
                                  LessonType lessonType,
                                  String teacher,
                                  String room) {
    }

    private final ObjectMapper objectMapper;
    private volatile List<ReferenceRecord> records;
    private volatile Map<String, Set<String>> teacherKeysBySubject;
    private volatile Map<String, Set<String>> teacherKeysByGroupSubject;
    private volatile Map<String, Set<String>> flowGroupsBySubject;
    private volatile Map<String, Set<String>> preferredDaySlotsByGroupSubject;

    public ReferenceScheduleService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<ReferenceRecord> records() {
        load();
        return records;
    }

    public Set<String> teacherKeysForSubject(String subjectName) {
        load();
        return teacherKeysBySubject.getOrDefault(subjectKey(subjectName), Set.of());
    }

    public Set<String> teacherKeysForGroupSubject(String groupName, String subjectName) {
        load();
        return teacherKeysByGroupSubject.getOrDefault(groupSubjectKey(groupName, subjectName), Set.of());
    }

    public Set<DayOfWeek> preferredDays(String groupName, String subjectName) {
        load();
        Set<DayOfWeek> days = new HashSet<>();
        for (String key : preferredDaySlotsByGroupSubject.getOrDefault(
                groupSubjectKey(groupName, subjectName), Set.of())) {
            int separator = key.indexOf('|');
            if (separator > 0) {
                days.add(DayOfWeek.valueOf(key.substring(0, separator)));
            }
        }
        return days;
    }

    public Set<Integer> preferredSlots(String groupName, String subjectName) {
        load();
        Set<Integer> slots = new HashSet<>();
        for (String key : preferredDaySlotsByGroupSubject.getOrDefault(
                groupSubjectKey(groupName, subjectName), Set.of())) {
            int separator = key.indexOf('|');
            if (separator > 0) {
                try {
                    slots.add(Integer.parseInt(key.substring(separator + 1)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return slots;
    }

    public Set<String> flowGroupsForSubject(String subjectName) {
        load();
        return flowGroupsBySubject.getOrDefault(subjectKey(subjectName), Set.of());
    }

    public boolean hasReferenceData() {
        return !records().isEmpty();
    }

    public static String teacherKey(String lastName, String firstName, String middleName) {
        return (safe(lastName) + safe(firstName) + safe(middleName)).toLowerCase(Locale.ROOT);
    }

    public static String teacherKey(Teacher teacher) {
        if (teacher == null) return "";
        return teacherKey(teacher.getLastName(), teacher.getFirstName(), teacher.getMiddleName());
    }

    public static String teacherKey(String displayName) {
        if (displayName == null) return "";
        String[] tokens = displayName.trim().split("\\s+");
        if (tokens.length == 0) return "";
        String lastName = tokens[0];
        String firstName = "";
        String middleName = "";
        if (tokens.length > 1) {
            String initials = tokens[1].replace(".", "");
            if (!initials.isBlank()) {
                firstName = initials.substring(0, 1);
                if (initials.length() > 1) {
                    middleName = initials.substring(1, 2);
                }
            }
        }
        return teacherKey(lastName, firstName, middleName);
    }

    private void load() {
        if (records != null) return;
        synchronized (this) {
            if (records != null) return;
            records = readRecords();
            teacherKeysBySubject = buildTeacherKeys(records);
            teacherKeysByGroupSubject = buildGroupSubjectTeacherKeys(records);
            flowGroupsBySubject = buildFlowGroups(records);
            preferredDaySlotsByGroupSubject = buildPreferredDaySlots(records);
        }
    }

    private List<ReferenceRecord> readRecords() {
        ClassPathResource resource = new ClassPathResource("reference-schedule.json");
        if (!resource.exists()) {
            return List.of();
        }
        try (InputStream input = resource.getInputStream()) {
            JsonNode root = objectMapper.readTree(input);
            List<ReferenceRecord> result = new ArrayList<>();
            for (JsonNode node : root) {
                String date = text(node, "date");
                String group = text(node, "group");
                String subject = text(node, "subject");
                if (date.isBlank() || group.isBlank() || subject.isBlank()) {
                    continue;
                }
                Integer pair = node.path("timeSlot").isNumber() ? node.path("timeSlot").asInt() : null;
                if (pair == null || pair <= 0) {
                    continue;
                }
                result.add(new ReferenceRecord(
                        LocalDate.parse(date),
                        pair,
                        group.trim(),
                        subject.trim(),
                        lessonType(text(node, "type")),
                        blankToDefault(text(node, "teacher"), DEFAULT_TEACHER),
                        blankToDefault(text(node, "room"), DEFAULT_ROOM)
                ));
            }
            return List.copyOf(result);
        } catch (Exception exception) {
            return List.of();
        }
    }

    private Map<String, Set<String>> buildTeacherKeys(List<ReferenceRecord> source) {
        Map<String, Set<String>> map = new HashMap<>();
        for (ReferenceRecord record : source) {
            if (DEFAULT_TEACHER.equals(record.teacher())) continue;
            String key = teacherKey(record.teacher());
            if (key.isBlank()) continue;
            map.computeIfAbsent(subjectKey(record.subject()), ignored -> new HashSet<>()).add(key);
        }
        return map;
    }

    private Map<String, Set<String>> buildGroupSubjectTeacherKeys(List<ReferenceRecord> source) {
        Map<String, Set<String>> map = new HashMap<>();
        for (ReferenceRecord record : source) {
            if (DEFAULT_TEACHER.equals(record.teacher())) continue;
            String key = teacherKey(record.teacher());
            if (key.isBlank()) continue;
            map.computeIfAbsent(groupSubjectKey(record.group(), record.subject()), ignored -> new HashSet<>()).add(key);
        }
        return map;
    }

    private Map<String, Set<String>> buildPreferredDaySlots(List<ReferenceRecord> source) {
        Map<String, Set<String>> map = new HashMap<>();
        for (ReferenceRecord record : source) {
            map.computeIfAbsent(groupSubjectKey(record.group(), record.subject()), ignored -> new HashSet<>())
                    .add(record.date().getDayOfWeek().name() + "|" + record.timeSlot());
        }
        return map;
    }

    private Map<String, Set<String>> buildFlowGroups(List<ReferenceRecord> source) {
        Map<String, Map<String, Set<String>>> groupsByLesson = new LinkedHashMap<>();
        for (ReferenceRecord record : source) {
            String lessonKey = record.date() + "|" + record.timeSlot() + "|"
                    + subjectKey(record.subject()) + "|" + teacherKey(record.teacher());
            groupsByLesson.computeIfAbsent(lessonKey, ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(subjectKey(record.subject()), ignored -> new HashSet<>())
                    .add(record.group());
        }
        Map<String, Set<String>> flows = new HashMap<>();
        for (Map<String, Set<String>> bySubject : groupsByLesson.values()) {
            for (Map.Entry<String, Set<String>> entry : bySubject.entrySet()) {
                if (entry.getValue().size() > 1) {
                    flows.computeIfAbsent(entry.getKey(), ignored -> new HashSet<>()).addAll(entry.getValue());
                }
            }
        }
        return flows;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asString().trim();
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static LessonType lessonType(String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (value.startsWith("ЛК") || value.startsWith("L")) return LessonType.LECTURE;
        if (value.startsWith("ЛБ") || value.startsWith("LAB")) return LessonType.LAB;
        return LessonType.PRACTICE;
    }

    private static String subjectKey(String subject) {
        return safe(subject).toLowerCase(Locale.ROOT);
    }

    private static String groupSubjectKey(String groupName, String subjectName) {
        return safe(groupName).toLowerCase(Locale.ROOT) + "|" + subjectKey(subjectName);
    }

    private static String safe(String value) {
        return value == null ? "" : value.replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
