package com.wol.backend.service;

import com.wol.backend.dto.AiChatMessage;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.Teacher;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ContextBuilderService {

    private static final Locale RU = Locale.forLanguageTag("ru");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy", RU);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", RU);
    private static final Pattern GROUP_PATTERN =
            Pattern.compile("(?iuU)\\b[А-ЯЁA-Z]{2,}(?:-[А-ЯЁA-Z0-9]+)+\\b");
    private static final Pattern TEACHER_NAME_PATTERN =
            Pattern.compile("(?iu)(?:преподавател[а-я]*|препод[а-я]*)\\s+([А-ЯЁ][а-яё]+(?:\\s+[А-ЯЁ][а-яё]+)?)");

    private final GroupRepository groupRepository;
    private final TeacherRepository teacherRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;

    public ContextBuilderService(GroupRepository groupRepository,
                                 TeacherRepository teacherRepository,
                                 ScheduleEntryRepository scheduleEntryRepository) {
        this.groupRepository = groupRepository;
        this.teacherRepository = teacherRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
    }

    public String buildContext(String userMessage) {
        return buildContext(userMessage, List.of());
    }

    public String buildContext(String userMessage, List<AiChatMessage> history) {
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate nextWeekStart = weekStart.plusWeeks(1);
        LocalDate nextWeekEnd = nextWeekStart.plusDays(6);
        String message = userMessage == null ? "" : userMessage.trim();
        String normalized = message.toLowerCase(Locale.ROOT);

        StringBuilder context = new StringBuilder();
        context.append("КОНТЕКСТ:\n");
        context.append("Текущая дата: ").append(DATE_FORMAT.format(today))
                .append(" (").append(dayName(today)).append("), ").append(today).append(".\n");
        context.append("Начало текущей недели (Пн): ").append(DATE_FORMAT.format(weekStart))
                .append(", ").append(weekStart).append(".\n");
        context.append("Конец текущей недели (Вс): ").append(DATE_FORMAT.format(weekEnd))
                .append(", ").append(weekEnd).append(".\n");
        context.append("Начало следующей недели (Пн): ").append(DATE_FORMAT.format(nextWeekStart))
                .append(", ").append(nextWeekStart).append(".\n");
        context.append("Конец следующей недели (Вс): ").append(DATE_FORMAT.format(nextWeekEnd))
                .append(", ").append(nextWeekEnd).append(".\n");
        LocalDate tomorrow = today.plusDays(1);
        context.append("Завтра: ").append(DATE_FORMAT.format(tomorrow))
                .append(" (").append(dayName(tomorrow)).append("), ").append(tomorrow).append(".\n");

        List<Group> groups = findGroups(message);
        Matcher currentGroupMatcher = GROUP_PATTERN.matcher(message);
        String currentGroupReference = currentGroupMatcher.find() ? currentGroupMatcher.group() : null;

        if (groups.isEmpty() && currentGroupReference == null && history != null) {
            for (int i = history.size() - 1; i >= 0; i--) {
                AiChatMessage previous = history.get(i);
                if (previous == null
                        || previous.content() == null
                        || previous.content().isBlank()
                        || !"user".equalsIgnoreCase(previous.role())) {
                    continue;
                }
                List<Group> previousGroups = findGroups(previous.content());
                if (!previousGroups.isEmpty()) {
                    groups = previousGroups;
                    break;
                }
            }
        }

        if (!groups.isEmpty()) {
            for (Group group : groups) {
                context.append("\nГруппа ").append(group.getName());
                List<String> details = new ArrayList<>();
                if (group.getFaculty() != null && !group.getFaculty().isBlank()) {
                    details.add(group.getFaculty());
                }
                if (group.getCourse() != null) {
                    details.add(group.getCourse() + " курс");
                }
                if (!details.isEmpty()) {
                    context.append(" (").append(String.join(", ", details)).append(")");
                }
                context.append(":\n");

                List<ScheduleEntry> entries = scheduleEntryRepository
                        .findByDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(
                                weekStart, weekEnd, group.getId());
                appendSchedule(context, entries, today, false);
            }
        } else {
            if (currentGroupReference != null) {
                context.append("\nВнимание: данные по группе ")
                        .append(currentGroupReference)
                        .append(" не найдены в базе. Сообщи пользователю, что информации нет.\n");
            }
        }

        List<Teacher> teachers = teacherRepository.findAll().stream()
                .filter(teacher -> matchesTeacher(normalized, teacher))
                .sorted(Comparator.comparing(this::teacherFullName))
                .toList();

        if (!teachers.isEmpty()) {
            for (Teacher teacher : teachers) {
                context.append("\nПреподаватель ").append(teacherFullName(teacher));
                if (teacher.getDepartment() != null && !teacher.getDepartment().isBlank()) {
                    context.append(" (").append(teacher.getDepartment()).append(")");
                }
                context.append(":\n");

                List<ScheduleEntry> entries = scheduleEntryRepository
                        .findByDateBetweenAndTeacherIdOrderByDateAscTimeSlotPairNumberAsc(
                                weekStart, weekEnd, teacher.getId());
                appendSchedule(context, entries, today, true);
            }
        } else {
            Matcher teacherMatcher = TEACHER_NAME_PATTERN.matcher(message);
            if (teacherMatcher.find()) {
                context.append("\nВнимание: данные по преподавателю ")
                        .append(teacherMatcher.group(1))
                        .append(" не найдены в базе. Сообщи пользователю, что информации нет.\n");
            }
        }

        return context.toString();
    }

    private void appendSchedule(StringBuilder context, List<ScheduleEntry> entries,
                                LocalDate today, boolean includeGroup) {
        List<ScheduleEntry> todayEntries = entries.stream()
                .filter(entry -> today.equals(entry.getDate()))
                .toList();
        context.append("  Сегодня (").append(dayName(today)).append("): ")
                .append(formatEntries(todayEntries, includeGroup)).append("\n");

        if (entries.isEmpty()) {
            context.append("  На текущей неделе записей нет.\n");
            return;
        }

        context.append("  На текущей неделе:\n");
        Map<LocalDate, List<ScheduleEntry>> byDate = entries.stream()
                .collect(Collectors.groupingBy(
                        ScheduleEntry::getDate,
                        () -> new TreeMap<>(Comparator.naturalOrder()),
                        Collectors.toList()
                ));

        for (Map.Entry<LocalDate, List<ScheduleEntry>> day : byDate.entrySet()) {
            context.append("    ").append(DATE_FORMAT.format(day.getKey()))
                    .append(" (").append(dayName(day.getKey())).append("): ")
                    .append(formatEntries(day.getValue(), includeGroup)).append("\n");
        }
    }

    private String formatEntries(List<ScheduleEntry> entries, boolean includeGroup) {
        if (entries.isEmpty()) {
            return "пар нет";
        }

        return entries.stream()
                .map(entry -> formatEntry(entry, includeGroup))
                .collect(Collectors.joining("; "));
    }

    private String formatEntry(ScheduleEntry entry, boolean includeGroup) {
        StringBuilder item = new StringBuilder();
        if (entry.getTimeSlot() != null && entry.getTimeSlot().getPairNumber() != null) {
            item.append(entry.getTimeSlot().getPairNumber()).append(" пара");
            if (entry.getTimeSlot().getStartTime() != null && entry.getTimeSlot().getEndTime() != null) {
                item.append(" (").append(TIME_FORMAT.format(entry.getTimeSlot().getStartTime()))
                        .append("–").append(TIME_FORMAT.format(entry.getTimeSlot().getEndTime())).append(")");
            }
        } else {
            item.append("Пара");
        }

        item.append(": ");
        item.append(entry.getSubject() == null ? "дисциплина не указана" : entry.getSubject().getName());
        item.append(" (").append(lessonTypeName(entry.getLessonType())).append(")");
        item.append(", преподаватель ").append(teacherFullName(entry.getTeacher()));
        item.append(", аудитория ").append(entry.getRoom() == null ? "не указана" : entry.getRoom().getNumber());
        if (includeGroup && entry.getGroup() != null) {
            item.append(", группа ").append(entry.getGroup().getName());
        }
        item.append(" [").append(statusName(entry.getStatus())).append("]");
        return item.toString();
    }

    private List<Group> findGroups(String text) {
        String normalized = text == null ? "" : text.toLowerCase(Locale.ROOT);
        return groupRepository.findAll().stream()
                .filter(group -> group.getName() != null && !group.getName().isBlank())
                .filter(group -> normalized.contains(group.getName().toLowerCase(Locale.ROOT)))
                .sorted(Comparator.comparing(Group::getName))
                .toList();
    }

    private boolean matchesTeacher(String normalizedMessage, Teacher teacher) {
        return containsName(normalizedMessage, teacher.getLastName())
                || containsName(normalizedMessage, teacher.getFirstName())
                || containsName(normalizedMessage, teacher.getMiddleName());
    }

    private boolean containsName(String normalizedMessage, String value) {
        return value != null && value.length() >= 3
                && normalizedMessage.contains(value.toLowerCase(Locale.ROOT));
    }

    private String teacherFullName(Teacher teacher) {
        if (teacher == null) {
            return "не указан";
        }

        String lastName = teacher.getLastName() == null ? "" : teacher.getLastName();
        String firstName = teacher.getFirstName() == null ? "" : teacher.getFirstName();
        String middleName = teacher.getMiddleName() == null ? "" : teacher.getMiddleName();
        String initials = (firstName.isBlank() ? "" : firstName.substring(0, 1) + ".")
                + (middleName.isBlank() ? "" : middleName.substring(0, 1) + ".");
        return (lastName + " " + initials).trim();
    }

    private String lessonTypeName(LessonType lessonType) {
        if (lessonType == null) {
            return "занятие";
        }
        return switch (lessonType) {
            case LECTURE -> "лекция";
            case PRACTICE -> "практика";
            case LAB -> "лабораторная";
        };
    }

    private String statusName(ScheduleStatus status) {
        return status == ScheduleStatus.DRAFT ? "черновик" : "опубликовано";
    }

    private String dayName(LocalDate date) {
        String name = date.getDayOfWeek().getDisplayName(TextStyle.FULL, RU);
        if (name.isEmpty()) {
            return name;
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
