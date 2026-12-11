package com.wol.backend.service;

import com.wol.backend.dto.PendingBulkDelete;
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
import com.wol.backend.repository.TeacherReportRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final Pattern PAIR_WITH_DIGIT = Pattern.compile(
            "(?iuU)\\b([1-6])\\b[\\s\\-]*(?:[а-я]+\\s*)?пар[а-я]*");
    private static final Pattern ORDINAL_PAIR = Pattern.compile(
            "(?iuU)\\b(перв(?:ая|ой|ую|ый)|втор(?:ая|ой|ую|ый)|трет(?:ья|ьей|ью|ий)"
                    + "|четверт(?:ая|ой|ую|ый)|пят(?:ая|ой|ую|ый)|шест(?:ая|ой|ую|ый))\\b");
    private static final Pattern MASS_DELETE = Pattern.compile(
            "(?iuU)\\b(?:все|всё|весь|всю|всех|очист[а-я]*)\\b");
    private static final Pattern RANGE_WORDS = Pattern.compile(
            "(?iuU)(на этой неделе|за всю неделю|на неделе|на всю неделю|на неделю|эту неделю|на выходных|на следующей неделе)");

    public record ActionResult(String reply, PendingBulkDelete pendingBulkDelete) {

        public static ActionResult message(String reply) {
            return new ActionResult(reply, null);
        }
    }

    private final ObjectMapper objectMapper;
    private final GroupRepository groupRepository;
    private final SubjectRepository subjectRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final ScheduleService scheduleService;
    private final ScheduleGeneratorService scheduleGeneratorService;
    private final TeacherReportRepository teacherReportRepository;

    public AiActionService(ObjectMapper objectMapper,
                           GroupRepository groupRepository,
                           SubjectRepository subjectRepository,
                           TeacherRepository teacherRepository,
                           RoomRepository roomRepository,
                           TimeSlotRepository timeSlotRepository,
                           ScheduleEntryRepository scheduleEntryRepository,
                           ScheduleService scheduleService,
                           ScheduleGeneratorService scheduleGeneratorService,
                           TeacherReportRepository teacherReportRepository) {
        this.objectMapper = objectMapper;
        this.groupRepository = groupRepository;
        this.subjectRepository = subjectRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleService = scheduleService;
        this.scheduleGeneratorService = scheduleGeneratorService;
        this.teacherReportRepository = teacherReportRepository;
    }

    public Optional<ActionResult> handleAction(String llmResponse) {
        return handleAction(llmResponse, "");
    }

    public Optional<ActionResult> handleAction(String llmResponse, String userMessage) {
        String json = extractJson(llmResponse);
        if (json == null) {
            return Optional.empty();
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (RuntimeException exception) {
            if (llmResponse != null && (llmResponse.contains("\"action\"")
                    || llmResponse.contains("CREATE_SCHEDULE")
                    || llmResponse.contains("DELETE_SCHEDULE"))) {
                return Optional.of(ActionResult.message(
                        "Не удалось разобрать команду. Попробуйте переформулировать запрос."));
            }
            return Optional.empty();
        }

        if (!root.isObject()) {
            return Optional.empty();
        }

        String action = text(root, "action");
        String error = text(root, "error");
        if (!error.isBlank()) {
            return Optional.of(ActionResult.message(error));
        }
        if (action.isBlank()) {
            return Optional.empty();
        }
        String message = userMessage == null ? "" : userMessage;
        if ("CREATE_SCHEDULE".equalsIgnoreCase(action)) {
            return Optional.of(ActionResult.message(executeCreateSchedule(root, message)));
        }
        if ("DELETE_SCHEDULE".equalsIgnoreCase(action)) {
            return Optional.of(executeDeleteSchedule(root, message));
        }
        if ("GENERATE_SCHEDULE".equalsIgnoreCase(action)) {
            return Optional.of(executeGenerateSchedule(root, message));
        }

        return Optional.of(ActionResult.message("Извините, я пока не умею выполнять это действие. "
                + "Это появится в следующем обновлении."));
    }

    private String executeCreateSchedule(JsonNode root, String userMessage) {
        Integer messagePair = parsePairFromMessage(userMessage);
        if (messagePair == null) {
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

        Integer pairNumber = messagePair;

        Group group = findGroup(groupName);
        if (group == null) {
            return "Не удалось найти группу «" + groupName
                    + "». Проверьте, существует ли она в справочнике.";
        }

        Subject subject = findSubject(subjectName);
        if (subject == null) {
            return "Не удалось найти информацию о дисциплине «" + subjectName
                    + "». Проверьте, существует ли она в справочнике.";
        }

        TimeSlot timeSlot = timeSlotRepository.findByPairNumber(pairNumber).orElse(null);
        if (timeSlot == null) {
            return "Не удалось найти пару №" + pairNumber + " в справочнике временных слотов.";
        }

        Teacher teacher = resolveTeacher(text(root, "teacher"), group, subject);
        if (teacher == null) {
            return "Не удалось определить преподавателя для дисциплины «"
                    + subject.getName() + "». Уточните преподавателя.";
        }

        Room room = resolveRoom(text(root, "room"), date, timeSlot);
        if (room == null) {
            return "Не удалось найти свободную аудиторию на " + DATE_FORMAT.format(date)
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
                ScheduleStatus.DRAFT,
                null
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
        } catch (RuntimeException exception) {
            return "Не удалось выполнить действие. Проверьте, что группа, дисциплина "
                    + "и аудитория существуют в справочниках.";
        }
    }

    private ActionResult executeDeleteSchedule(JsonNode root, String userMessage) {
        String groupName = text(root, "group");
        if (groupName.isBlank()) {
            return ActionResult.message("❓ Уточните группу.");
        }

        Group group = findGroup(groupName);
        if (group == null) {
            return ActionResult.message("Не удалось найти группу «" + groupName
                    + "». Проверьте, существует ли она в справочнике.");
        }

        String subjectName = text(root, "subject");
        Subject subject = subjectName.isBlank() ? null : findSubject(subjectName);
        if (!subjectName.isBlank() && subject == null) {
            return ActionResult.message("Не удалось найти информацию о дисциплине «"
                    + subjectName + "». Проверьте, существует ли она в справочнике.");
        }

        boolean rangeRequested = hasRangeRequest(root, userMessage);
        boolean massRequested = isMassDeleteRequest(userMessage);

        if (rangeRequested) {
            LocalDate startDate = resolveRangeStart(root, userMessage);
            LocalDate endDate = resolveRangeEnd(root, userMessage);
            if (startDate == null || endDate == null) {
                return ActionResult.message(
                        "❓ Уточните период удаления (например: «на этой неделе»).");
            }
            if (endDate.isBefore(startDate)) {
                LocalDate tmp = startDate;
                startDate = endDate;
                endDate = tmp;
            }
            Integer pairNumber = resolvePairNumber(root, userMessage);
            if (!massRequested && pairNumber == null) {
                return ActionResult.message("❓ Уточните номер пары для удаления.");
            }
            return prepareBulkDelete(group, subject, startDate, endDate, pairNumber);
        }

        String dateText = text(root, "date");
        if (dateText.isBlank()) {
            return ActionResult.message("❓ Уточните дату занятия в формате YYYY-MM-DD.");
        }
        LocalDate date = parseDate(dateText);
        if (date == null) {
            return ActionResult.message(
                    "❓ Не удалось распознать дату. Укажите её в формате YYYY-MM-DD.");
        }

        if (massRequested) {
            return prepareBulkDelete(group, subject, date, date, resolvePairNumber(root, userMessage));
        }

        Integer pairNumber = parsePairFromMessage(userMessage);
        if (pairNumber == null) {
            return ActionResult.message("❓ Уточните номер пары для удаления.");
        }
        if (subject == null) {
            return ActionResult.message("❓ Уточните дисциплину.");
        }

        TimeSlot timeSlot = timeSlotRepository.findByPairNumber(pairNumber).orElse(null);
        if (timeSlot == null) {
            return ActionResult.message("Не удалось найти пару №" + pairNumber
                    + " в справочнике временных слотов.");
        }

        Optional<ScheduleEntry> entry = scheduleEntryRepository
                .findFirstByGroupIdAndSubjectIdAndDateAndTimeSlotId(
                        group.getId(), subject.getId(), date, timeSlot.getId());
        if (entry.isEmpty()) {
            return ActionResult.message(
                    "⚠️ Не удалось найти занятий, подходящих под ваш запрос. Проверьте дату и номер пары.");
        }

        try {
            scheduleService.delete(entry.get().getId());
            return ActionResult.message("✅ Успешно удалено пар: 1. " + subject.getName()
                    + " для " + group.getName()
                    + " (" + DATE_FORMAT.format(date) + ", " + pairNumber + " пара).");
        } catch (NotFoundException exception) {
            return ActionResult.message("Ошибка: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ActionResult.message(
                    "Не удалось удалить пару. Попробуйте ещё раз или проверьте данные.");
        }
    }

    private ActionResult executeGenerateSchedule(JsonNode root, String userMessage) {
        LocalDate startDate = resolveGenerationStart(root, userMessage);
        LocalDate endDate = resolveGenerationEnd(root, userMessage, startDate);
        if (startDate == null || endDate == null) {
            return ActionResult.message("❓ Уточните период генерации расписания.");
        }
        if (endDate.isBefore(startDate)) {
            LocalDate tmp = startDate;
            startDate = endDate;
            endDate = tmp;
        }

        String groupName = text(root, "group");
        String faculty = text(root, "faculty");
        com.wol.backend.dto.GeneratorRequest request = new com.wol.backend.dto.GeneratorRequest();
        request.setFaculty(faculty.isBlank() ? null : faculty);
        request.setGroup(groupName.isBlank() ? null : groupName);
        request.setWeekStart(startDate);
        request.setEndDate(endDate);
        request.setAvoidTeacherConflicts(true);
        request.setAvoidRoomConflicts(true);
        request.setAvoidGroupConflicts(true);
        request.setRespectRoomTypes(true);
        request.setConstraints(extractConstraints(root));

        List<String> wishes = describeConstraintList(request.getConstraints());
        String ack = wishes.isEmpty()
                ? "⏳ Запускаю генерацию расписания..."
                : "⏳ Принял пожелания (" + wishes.size() + ": " + String.join("; ", wishes)
                + "). Запускаю генерацию...";

        try {
            com.wol.backend.dto.GeneratorResult result = scheduleGeneratorService.generate(request);
            StringBuilder reply = new StringBuilder();
            reply.append(ack).append("\n\n");
            reply.append("✅ Расписание на период ").append(DATE_FORMAT.format(startDate))
                    .append(" — ").append(DATE_FORMAT.format(endDate)).append(" сгенерировано.");
            reply.append(" Учтено пожеланий: ").append(result.appliedConstraints() == null ? 0 : result.appliedConstraints().size()).append(".");
            reply.append(" Найдено жестких конфликтов: ").append(result.conflictsCount()).append(".");
            if (result.unplacedConstraints() != null && !result.unplacedConstraints().isEmpty()) {
                reply.append(" Учтено не всех пожеланий: ").append(result.unplacedConstraints().size()).append(".");
            }
            reply.append("\n[Открыть в Конструкторе](/admin/schedule-builder)");
            return ActionResult.message(reply.toString());
        } catch (RuntimeException exception) {
            return ActionResult.message("Не удалось запустить генерацию: " + exception.getMessage());
        }
    }

    private LocalDate resolveGenerationStart(JsonNode root, String userMessage) {
        String startDate = text(root, "startDate");
        if (!startDate.isBlank()) return parseDate(startDate);
        String date = text(root, "date");
        if (!date.isBlank()) return parseDate(date);
        String normalized = userMessage == null ? "" : userMessage.toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now();
        if (normalized.contains("следующ")) return today.with(DayOfWeek.MONDAY).plusWeeks(1);
        if (normalized.contains("эт") && normalized.contains("недел")) return today.with(DayOfWeek.MONDAY);
        return today.with(DayOfWeek.MONDAY);
    }

    private LocalDate resolveGenerationEnd(JsonNode root, String userMessage, LocalDate startDate) {
        String endDate = text(root, "endDate");
        if (!endDate.isBlank()) return parseDate(endDate);
        String date = text(root, "date");
        if (!date.isBlank()) return parseDate(date);
        String normalized = userMessage == null ? "" : userMessage.toLowerCase(Locale.ROOT);
        LocalDate base = startDate == null ? LocalDate.now().with(DayOfWeek.MONDAY) : startDate;
        if (normalized.contains("следующ")) return base.with(DayOfWeek.MONDAY).plusDays(6);
        if (normalized.contains("эт") && normalized.contains("недел")) return LocalDate.now().with(DayOfWeek.MONDAY).plusDays(6);
        return base.plusDays(6);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractConstraints(JsonNode root) {
        JsonNode node = root.get("constraints");
        if (node == null || node.isNull() || !node.isObject()) return Map.of();
        Object obj = objectMapper.convertValue(node, Object.class);
        return obj instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    @SuppressWarnings("unchecked")
    private List<String> describeConstraintList(Map<String, Object> constraints) {
        if (constraints == null) return List.of();
        List<String> out = new java.util.ArrayList<>();
        Object avoid = constraints.get("avoid_teacher_on_day");
        if (avoid instanceof List<?> list) for (Object item : list) if (item instanceof Map<?, ?> m)
            out.add("Не ставить " + String.valueOf(m.get("teacher")) + " в " + String.valueOf(m.get("day")));
        Object pref = constraints.get("subject_time_preference");
        if (pref instanceof List<?> list) for (Object item : list) if (item instanceof Map<?, ?> m)
            out.add(String.valueOf(m.get("subject")) + " " + (m.containsKey("type") ? String.valueOf(m.get("type")) : "") + " " + String.valueOf(m.get("timeOfDay")));
        Object room = constraints.get("room_type_preference");
        if (room instanceof List<?> list) for (Object item : list) if (item instanceof Map<?, ?> m)
            out.add(String.valueOf(m.get("subject")) + " в " + String.valueOf(m.get("roomType")));
        Object max = constraints.get("max_lessons_per_day");
        if (max instanceof List<?> list) for (Object item : list) if (item instanceof Map<?, ?> m)
            out.add("Макс. пар/день " + String.valueOf(m.get("group")) + ": " + String.valueOf(m.get("max")));
        return out;
    }

    private ActionResult prepareBulkDelete(Group group, Subject subject,
                                           LocalDate startDate, LocalDate endDate,
                                           Integer pairNumber) {
        List<ScheduleEntry> entries = findEntriesForBulkDelete(group, subject, startDate, endDate, pairNumber);
        if (entries.isEmpty()) {
            return ActionResult.message(
                    "⚠️ Не удалось найти занятий, подходящих под ваш запрос. Проверьте дату и номер пары.");
        }

        String subjectPart = subject == null
                ? ""
                : " по дисциплине «" + subject.getName() + "»";
        String targetPart = pairNumber == null
                ? "все занятия"
                : pairNumber + "-ю пару";
        String periodPart = formatPeriod(startDate, endDate);
        String reply = "Найдено " + entries.size() + " " + pairWord(entries.size())
                + ". Вы уверены, что хотите удалить " + targetPart + subjectPart
                + " для группы " + group.getName() + " " + periodPart
                + "? Напишите «Да» для подтверждения.";
        PendingBulkDelete pending = new PendingBulkDelete(
                group.getName(),
                startDate.equals(endDate) ? startDate.toString() : null,
                startDate.toString(),
                endDate.toString(),
                pairNumber,
                subject == null ? null : subject.getName());
        return new ActionResult(reply, pending);
    }

    @Transactional
    public ActionResult confirmBulkDelete(PendingBulkDelete pending) {
        if (pending == null || pending.group() == null || pending.group().isBlank()) {
            return ActionResult.message(
                    "Не удалось подтвердить массовое удаление. Повторите запрос.");
        }

        Group group = findGroup(pending.group());
        if (group == null) {
            return ActionResult.message("Не удалось найти группу «" + pending.group()
                    + "». Массовое удаление отменено.");
        }

        LocalDate startDate = pending.startDate() != null && !pending.startDate().isBlank()
                ? parseDate(pending.startDate())
                : parseDate(pending.date());
        LocalDate endDate = pending.endDate() != null && !pending.endDate().isBlank()
                ? parseDate(pending.endDate())
                : startDate;
        if (startDate == null || endDate == null) {
            return ActionResult.message(
                    "Не удалось распознать дату. Массовое удаление отменено.");
        }

        Subject subject = pending.subject() == null || pending.subject().isBlank()
                ? null
                : findSubject(pending.subject());
        if (pending.subject() != null && !pending.subject().isBlank() && subject == null) {
            return ActionResult.message("Не удалось найти дисциплину «" + pending.subject()
                    + "». Массовое удаление отменено.");
        }

        List<ScheduleEntry> entries = findEntriesForBulkDelete(
                group, subject, startDate, endDate, pending.timeSlot());
        if (entries.isEmpty()) {
            return ActionResult.message(
                    "⚠️ Не удалось найти занятий, подходящих под ваш запрос. Проверьте дату и номер пары.");
        }

        int deletedCount = entries.size();
        List<UUID> entryIds = entries.stream()
                .map(ScheduleEntry::getId)
                .filter(Objects::nonNull)
                .toList();
        if (!entryIds.isEmpty()) {
            teacherReportRepository.deleteByScheduleEntryIdIn(entryIds);
        }
        scheduleEntryRepository.deleteAllById(entryIds);
        String subjectPart = subject == null
                ? ""
                : " по дисциплине «" + subject.getName() + "»";
        String targetPart = pending.timeSlot() == null
                ? "Все занятия"
                : "Пары " + pending.timeSlot() + "-й пары";
        return ActionResult.message("✅ Успешно удалено пар: " + deletedCount + ". " + targetPart
                + subjectPart + " для группы " + group.getName() + " "
                + formatPeriod(startDate, endDate) + " удалены.");
    }

    private List<ScheduleEntry> findEntriesForBulkDelete(Group group, Subject subject,
                                                         LocalDate startDate, LocalDate endDate,
                                                         Integer pairNumber) {
        List<ScheduleEntry> entries;
        if (pairNumber == null) {
            entries = scheduleEntryRepository
                    .findByGroupIdAndDateBetweenOrderByDateAscTimeSlotPairNumberAsc(
                            group.getId(), startDate, endDate);
        } else {
            entries = scheduleEntryRepository
                    .findByGroupIdAndTimeSlotPairNumberAndDateBetweenOrderByDateAsc(
                            group.getId(), pairNumber, startDate, endDate);
        }
        return entries.stream()
                .filter(entry -> subject == null
                        || (entry.getSubject() != null
                        && subject.getId().equals(entry.getSubject().getId())))
                .toList();
    }

    private boolean isMassDeleteRequest(String message) {
        return message != null && MASS_DELETE.matcher(message).find();
    }

    private boolean hasRangeRequest(JsonNode root, String message) {
        return hasText(root, "startDate")
                || hasText(root, "endDate")
                || (message != null && RANGE_WORDS.matcher(message).find());
    }

    private LocalDate resolveRangeStart(JsonNode root, String userMessage) {
        String startDate = text(root, "startDate");
        if (!startDate.isBlank()) {
            return parseDate(startDate);
        }
        String date = text(root, "date");
        if (!date.isBlank() && !isWeekRangeRequest(userMessage)) {
            return parseDate(date);
        }
        String normalized = userMessage == null ? "" : userMessage.toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now();
        if (normalized.contains("следующ")) {
            return today.with(DayOfWeek.MONDAY).plusWeeks(1);
        }
        if (normalized.contains("выходн")) {
            return today.with(DayOfWeek.SATURDAY);
        }
        return today.with(DayOfWeek.MONDAY);
    }

    private LocalDate resolveRangeEnd(JsonNode root, String userMessage) {
        String endDate = text(root, "endDate");
        if (!endDate.isBlank()) {
            return parseDate(endDate);
        }
        String date = text(root, "date");
        if (!date.isBlank() && !isWeekRangeRequest(userMessage)) {
            return parseDate(date);
        }
        String normalized = userMessage == null ? "" : userMessage.toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now();
        if (normalized.contains("следующ")) {
            return today.with(DayOfWeek.MONDAY).plusWeeks(1).plusDays(6);
        }
        if (normalized.contains("выходн")) {
            return today.with(DayOfWeek.SUNDAY);
        }
        return today.with(DayOfWeek.MONDAY).plusDays(6);
    }

    private boolean isWeekRangeRequest(String message) {
        return message != null && RANGE_WORDS.matcher(message).find();
    }

    private Integer resolvePairNumber(JsonNode root, String userMessage) {
        Integer fromMessage = parsePairFromMessage(userMessage);
        if (fromMessage != null) {
            return fromMessage;
        }
        JsonNode node = root.get("timeSlot");
        if (node == null || node.isNull() || node.asText("").isBlank()) {
            return null;
        }
        if (node.isNumber()) {
            int value = node.asInt();
            return value >= 1 && value <= 6 ? value : null;
        }
        String text = node.asText("").toLowerCase(Locale.ROOT);
        if (text.contains("null")) return null;
        Matcher matcher = Pattern.compile("\\d+").matcher(text);
        if (matcher.find()) {
            try {
                int value = Integer.parseInt(matcher.group());
                return value >= 1 && value <= 6 ? value : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String formatPeriod(LocalDate startDate, LocalDate endDate) {
        if (startDate.equals(endDate)) {
            return "на " + DATE_FORMAT.format(startDate);
        }
        return "за период с " + DATE_FORMAT.format(startDate) + " по " + DATE_FORMAT.format(endDate);
    }

    private boolean hasText(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node != null && !node.isNull() && !node.asText("").isBlank()
                && !"null".equalsIgnoreCase(node.asText("").trim());
    }

    private String pairWord(int count) {
        int lastTwo = count % 100;
        int last = count % 10;
        if (lastTwo >= 11 && lastTwo <= 14) {
            return "пар";
        }
        if (last == 1) {
            return "пара";
        }
        if (last >= 2 && last <= 4) {
            return "пары";
        }
        return "пар";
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

    private Integer parsePairFromMessage(String message) {
        String normalized = message == null ? "" : message.toLowerCase(Locale.ROOT).trim();
        if (normalized.matches("[1-6]")) {
            return Integer.parseInt(normalized);
        }
        if (normalized.contains("8:30") || normalized.contains("8.30")) return 1;
        if (normalized.contains("10:10") || normalized.contains("10.10")) return 2;
        if (normalized.contains("12:30") || normalized.contains("12.30")) return 3;
        if (normalized.contains("14:10") || normalized.contains("14.10")) return 4;

        Matcher digitPair = PAIR_WITH_DIGIT.matcher(normalized);
        if (digitPair.find()) {
            return Integer.parseInt(digitPair.group(1));
        }

        Matcher ordinalPair = ORDINAL_PAIR.matcher(normalized);
        if (ordinalPair.find()) {
            String ordinal = ordinalPair.group(1);
            if (ordinal.startsWith("перв")) return 1;
            if (ordinal.startsWith("втор")) return 2;
            if (ordinal.startsWith("трет")) return 3;
            if (ordinal.startsWith("четверт")) return 4;
            if (ordinal.startsWith("пят")) return 5;
            if (ordinal.startsWith("шест")) return 6;
        }
        return null;
    }

    private LocalDate parseDate(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now();
        if (normalized.equals("сегодня")) {
            return today;
        }
        if (normalized.equals("завтра")) {
            return today.plusDays(1);
        }
        if (normalized.equals("послезавтра")) {
            return today.plusDays(2);
        }
        if (normalized.contains("понедельник")) return today.with(DayOfWeek.MONDAY);
        if (normalized.contains("вторник")) return today.with(DayOfWeek.TUESDAY);
        if (normalized.contains("сред")) return today.with(DayOfWeek.WEDNESDAY);
        if (normalized.contains("четверг")) return today.with(DayOfWeek.THURSDAY);
        if (normalized.contains("пятниц")) return today.with(DayOfWeek.FRIDAY);
        if (normalized.contains("суббот")) return today.with(DayOfWeek.SATURDAY);
        if (normalized.contains("воскрес")) return today.with(DayOfWeek.SUNDAY);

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
