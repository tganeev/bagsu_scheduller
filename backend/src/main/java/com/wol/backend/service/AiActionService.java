package com.wol.backend.service;

import com.wol.backend.dto.ScheduleEntryRequest;
import com.wol.backend.dto.ScheduleEntryResponse;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.exception.ConflictException;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class AiActionService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter ALT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern PAIR_REFERENCE = Pattern.compile(
            "(?iu)(?:\\b[1-6]\\b[\\s\\-]*(?:[а-я]+\\s*)?пар[а-я]*"
                    + "|пар[а-я]*\\s*(?:№\\s*)?[1-6]\\b"
                    + "|\\b(?:перв|втор|трет|четверт|пят|шест)[а-я]*\\s+пар[а-я]*)");

    private final ObjectMapper objectMapper;
    private final GroupRepository groupRepository;
    private final SubjectRepository subjectRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final ScheduleService scheduleService;

    public AiActionService(ObjectMapper objectMapper,
                           GroupRepository groupRepository,
                           SubjectRepository subjectRepository,
                           TeacherRepository teacherRepository,
                           RoomRepository roomRepository,
                           TimeSlotRepository timeSlotRepository,
                           ScheduleEntryRepository scheduleEntryRepository,
                           ScheduleService scheduleService) {
        this.objectMapper = objectMapper;
        this.groupRepository = groupRepository;
        this.subjectRepository = subjectRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleService = scheduleService;
    }

    public Optional<String> handleAction(String llmResponse) {
        return handleAction(llmResponse, "");
    }

    public Optional<String> handleAction(String llmResponse, String userMessage) {
        String json = extractJson(llmResponse);
        if (json == null) {
            return Optional.empty();
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (RuntimeException exception) {
            if (llmResponse != null && (llmResponse.contains("\"action\"")
                    || llmResponse.contains("CREATE_SCHEDULE"))) {
                return Optional.of("Не удалось разобрать команду. Попробуйте переформулировать запрос.");
            }
            return Optional.empty();
        }

        if (!root.isObject()) {
            return Optional.empty();
        }

        String action = text(root, "action");
        String error = text(root, "error");
        if (!error.isBlank()) {
            return Optional.of(error);
        }
        if (action.isBlank()) {
            return Optional.empty();
        }
        if (!"CREATE_SCHEDULE".equalsIgnoreCase(action)) {
            return Optional.of("Ошибка: действие \"" + action + "\" пока не поддерживается.");
        }

        return Optional.of(executeCreateSchedule(root, userMessage == null ? "" : userMessage));
    }

    private String executeCreateSchedule(JsonNode root, String userMessage) {
        if (!PAIR_REFERENCE.matcher(userMessage).find()) {
            return "❓ Уточните, на какую пару поставить занятие?";
        }

        String groupName = text(root, "group");
        if (groupName.isBlank()) {
            return "❓ Уточните группу.";
        }

        String subjectName = text(root, "subject");
        if (subjectName.isBlank()) {
            return "❓ Уточните дисциплину.";
        }

        String dateText = text(root, "date");
        if (dateText.isBlank()) {
            return "❓ Уточните дату занятия в формате YYYY-MM-DD.";
        }
        LocalDate date = parseDate(dateText);
        if (date == null) {
            return "❓ Не удалось распознать дату. Укажите её в формате YYYY-MM-DD.";
        }

        Integer pairNumber = parsePairNumber(root.get("timeSlot"));
        if (pairNumber == null) {
            return "❓ Уточните, на какую пару поставить занятие?";
        }

        Group group = findGroup(groupName);
        if (group == null) {
            return "Ошибка: группа \"" + groupName + "\" не найдена в базе.";
        }

        Subject subject = findSubject(subjectName);
        if (subject == null) {
            return "Ошибка: дисциплина \"" + subjectName + "\" не найдена в базе.";
        }

        TimeSlot timeSlot = timeSlotRepository.findByPairNumber(pairNumber).orElse(null);
        if (timeSlot == null) {
            return "Ошибка: пара с номером " + pairNumber + " не найдена в базе.";
        }

        Teacher teacher = resolveTeacher(text(root, "teacher"), group, subject);
        if (teacher == null) {
            return "Ошибка: не удалось определить преподавателя для дисциплины \""
                    + subject.getName() + "\". Уточните преподавателя.";
        }

        Room room = resolveRoom(text(root, "room"), date, timeSlot);
        if (room == null) {
            return "Ошибка: нет свободной аудитории на " + DATE_FORMAT.format(date)
                    + ", " + pairNumber + " пара.";
        }

        LessonType lessonType = resolveLessonType(root);
        ScheduleEntryRequest request = new ScheduleEntryRequest(
                date,
                timeSlot.getId(),
                group.getId(),
                subject.getId(),
                teacher.getId(),
                room.getId(),
                lessonType,
                ScheduleStatus.DRAFT
        );

        try {
            ScheduleEntryResponse created = scheduleService.create(request);
            return "✅ Пара успешно создана: " + created.subject().getName()
                    + " для " + created.group().getName()
                    + " на " + DATE_FORMAT.format(created.date())
                    + " (" + created.timeSlot().getPairNumber() + " пара). "
                    + "Преподаватель: " + teacherName(created.teacher())
                    + ", аудитория: " + created.room().getNumber() + ".";
        } catch (ConflictException exception) {
            return "Ошибка: " + exception.getMessage();
        } catch (IllegalArgumentException | NotFoundException exception) {
            return "Ошибка: " + exception.getMessage();
        }
    }

    private Group findGroup(String name) {
        return groupRepository.findByName(name)
                .orElseGet(() -> groupRepository.findAll().stream()
                        .filter(group -> equalsName(group.getName(), name))
                        .findFirst()
                        .orElse(null));
    }

    private Subject findSubject(String name) {
        return subjectRepository.findByName(name)
                .orElseGet(() -> subjectRepository.findAll().stream()
                        .filter(subject -> equalsName(subject.getName(), name))
                        .findFirst()
                        .orElse(null));
    }

    private Teacher resolveTeacher(String teacherName, Group group, Subject subject) {
        if (!teacherName.isBlank()) {
            return teacherRepository.findAll().stream()
                    .filter(teacher -> matchesTeacher(teacher, teacherName))
                    .findFirst()
                    .orElse(null);
        }

        List<ScheduleEntry> subjectEntries =
                scheduleEntryRepository.findByGroupIdAndSubjectId(group.getId(), subject.getId());
        Teacher existingTeacher = subjectEntries.stream()
                .map(ScheduleEntry::getTeacher)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        if (existingTeacher != null) {
            return existingTeacher;
        }

        return teacherRepository.findAll().stream()
                .filter(teacher -> matchesDepartment(subject.getName(), teacher))
                .findFirst()
                .orElse(null);
    }

    private Room resolveRoom(String roomNumber, LocalDate date, TimeSlot timeSlot) {
        if (!roomNumber.isBlank()) {
            return roomRepository.findByNumber(roomNumber)
                    .orElseGet(() -> roomRepository.findAll().stream()
                            .filter(room -> equalsName(room.getNumber(), roomNumber))
                            .findFirst()
                            .orElse(null));
        }

        Set<UUID> occupiedRoomIds = scheduleEntryRepository
                .findByDateAndTimeSlotId(date, timeSlot.getId())
                .stream()
                .map(ScheduleEntry::getRoom)
                .filter(Objects::nonNull)
                .map(Room::getId)
                .collect(Collectors.toSet());

        return roomRepository.findAll().stream()
                .filter(room -> !occupiedRoomIds.contains(room.getId()))
                .findFirst()
                .orElse(null);
    }

    private LessonType resolveLessonType(JsonNode root) {
        String value = text(root, "lessonType");
        if (value.isBlank()) {
            value = text(root, "type");
        }
        String normalized = value.toUpperCase(Locale.ROOT);
        if (normalized.contains("LAB") || normalized.contains("ЛАБ")) {
            return LessonType.LAB;
        }
        if (normalized.contains("LECT") || normalized.contains("ЛЕК")) {
            return LessonType.LECTURE;
        }
        return LessonType.PRACTICE;
    }

    private Integer parsePairNumber(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.asInt();
        }
        String value = node.asText("");
        Matcher matcher = DIGITS.matcher(value);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Integer.parseInt(matcher.group());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private LocalDate parseDate(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("сегодня")) {
            return LocalDate.now();
        }
        if (normalized.equals("завтра")) {
            return LocalDate.now().plusDays(1);
        }
        if (normalized.equals("послезавтра")) {
            return LocalDate.now().plusDays(2);
        }

        String candidate = value.length() >= 10 ? value.substring(0, 10) : value;
        try {
            return LocalDate.parse(candidate);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDate.parse(value, ALT_DATE_FORMAT);
            } catch (DateTimeParseException exception) {
                return null;
            }
        }
    }

    private boolean matchesTeacher(Teacher teacher, String value) {
        String normalized = normalizeName(value);
        return containsName(normalized, teacher.getLastName())
                || containsName(normalized, teacher.getFirstName())
                || containsName(normalized, teacher.getMiddleName());
    }

    private boolean containsName(String normalizedValue, String namePart) {
        return namePart != null && namePart.length() >= 2
                && normalizedValue.contains(namePart.toLowerCase(Locale.ROOT));
    }

    private boolean matchesDepartment(String subjectName, Teacher teacher) {
        if (subjectName == null) {
            return false;
        }
        String subject = subjectName.toLowerCase(Locale.ROOT);
        String department = ((teacher.getDepartment() == null ? "" : teacher.getDepartment())
                + " " + (teacher.getLastName() == null ? "" : teacher.getLastName()))
                .toLowerCase(Locale.ROOT);
        if (subject.contains("матем")) return department.contains("матем");
        if (subject.contains("истор")) return department.contains("истор");
        if (subject.contains("эконом")) return department.contains("эконом");
        if (subject.contains("иностран") || subject.contains("англ")) return department.contains("иностран");
        if (subject.contains("физичес") || subject.contains("спорт")) return department.contains("физ");
        if (subject.contains("прав")) return department.contains("прав") || department.contains("юрид");
        return false;
    }

    private boolean equalsName(String actual, String expected) {
        return actual != null && normalizeName(actual).equals(normalizeName(expected));
    }

    private String normalizeName(String value) {
        return value == null ? "" : value.replace("\"", "").trim().toLowerCase(Locale.ROOT);
    }

    private String teacherName(Teacher teacher) {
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

    private String extractJson(String response) {
        if (response == null) {
            return null;
        }
        String cleaned = response.trim();
        if (cleaned.startsWith("```")) {
            int firstLineEnd = cleaned.indexOf('\n');
            if (firstLineEnd >= 0) {
                cleaned = cleaned.substring(firstLineEnd + 1);
            }
            int closingFence = cleaned.lastIndexOf("```");
            if (closingFence >= 0) {
                cleaned = cleaned.substring(0, closingFence);
            }
            cleaned = cleaned.trim();
        }

        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start < 0 || end < start) {
            return null;
        }
        return cleaned.substring(start, end + 1);
    }

    private String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return "";
        }
        return node.asText("").trim();
    }
}
