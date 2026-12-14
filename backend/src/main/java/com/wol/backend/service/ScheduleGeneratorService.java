package com.wol.backend.service;

import tools.jackson.databind.ObjectMapper;
import com.wol.backend.dto.GeneratorRequest;
import com.wol.backend.dto.GeneratorResult;
import com.wol.backend.dto.calendar.CalendarInfoResponse;
import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.CalendarPeriod;
import com.wol.backend.entity.CalendarPeriodType;
import com.wol.backend.entity.CurriculumEntry;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.CurriculumPlanItem;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.ScheduleVersionRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TeacherSubjectRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ScheduleGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleGeneratorService.class);

    private record Task(List<Group> groups, Subject subject, LessonType lessonType, List<Teacher> candidates,
                        String taskKey, List<LocalDate> allowedDays) {
        Group group() { return groups.get(0); }
    }

    private record GroupCalendar(AcademicCalendar calendar, List<LocalDate> allowedDays,
                                 int studyWeeks, Map<LocalDate, Integer> weekNumbers) {
    }

    private record Placement(LocalDate day, TimeSlot slot, Teacher teacher, Room room) {}

    private static final int WEEKLY_STUDY_DAYS = 5;

    private final GroupRepository groupRepository;
    private final CurriculumRepository curriculumRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final SubjectRepository subjectRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final ScheduleVersionRepository scheduleVersionRepository;
    private final ReferenceScheduleService referenceScheduleService;
    private final TeacherSubjectRepository teacherSubjectRepository;
    private final AcademicCalendarService academicCalendarService;
    private final ObjectMapper objectMapper;

    public ScheduleGeneratorService(GroupRepository groupRepository,
                                    CurriculumRepository curriculumRepository,
                                    TeacherRepository teacherRepository,
                                    RoomRepository roomRepository,
                                    TimeSlotRepository timeSlotRepository,
                                    SubjectRepository subjectRepository,
                                    ScheduleEntryRepository scheduleEntryRepository,
                                    ScheduleVersionRepository scheduleVersionRepository,
                                    ReferenceScheduleService referenceScheduleService,
                                    TeacherSubjectRepository teacherSubjectRepository,
                                    AcademicCalendarService academicCalendarService,
                                    ObjectMapper objectMapper) {
        this.groupRepository = groupRepository;
        this.curriculumRepository = curriculumRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.subjectRepository = subjectRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleVersionRepository = scheduleVersionRepository;
        this.referenceScheduleService = referenceScheduleService;
        this.teacherSubjectRepository = teacherSubjectRepository;
        this.academicCalendarService = academicCalendarService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CalendarInfoResponse calendarInfo(GeneratorRequest request) {
        List<String> faculties = normalizeFilter(request.faculties(), request.faculty());
        String groupFilter = request.group() == null ? "" : request.group().trim();
        List<String> studyForms = normalizeFilter(request.studyForms(), request.studyForm());
        List<String> levels = normalizeFilter(request.levels(), request.level());
        List<Integer> courses = normalizeCourses(request.courses(), request.course());
        LocalDate startDate = request.startDate() != null
                ? request.startDate()
                : (request.weekStart() == null ? LocalDate.now() : request.weekStart()).with(DayOfWeek.MONDAY);
        LocalDate endDate = request.endDate() != null ? request.endDate() : startDate.plusDays(6);
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Дата окончания не может быть раньше даты начала");
        }
        List<Group> groups = resolveGroups(faculties, groupFilter, request.groupIds(), studyForms, courses, levels);
        if (groups.isEmpty()) {
            return new CalendarInfoResponse(false, "Не найдены группы для генерации", null, 10, 0, 0, 0, List.of());
        }

        int semester = AcademicCalendarService.semesterFor(startDate);
        List<CurriculumEntry> curricula = buildCurricula(groups, semester);
        List<Teacher> teachers = teacherRepository.findAll();
        List<Room> rooms = resolveRooms(request.roomIds());
        List<LocalDate> fallbackDays = buildDays(startDate, endDate);
        Map<UUID, GroupCalendar> groupCalendars = buildGroupCalendars(groups, startDate, endDate, semester, fallbackDays);
        Map<String, List<Teacher>> taskTeachers = buildTaskTeacherMap(curricula, teachers);
        List<Task> rawTasks = buildTasks(curricula, fallbackDays, taskTeachers, groupCalendars);
        MergeResult merged = mergeTasks(rawTasks, request.groupLecturesIntoStreams());
        int taskCount = merged.tasks().size();
        int teacherCount = teachers.size();
        int roomCount = rooms.size();
        Map<UUID, AcademicCalendar> calendars = new LinkedHashMap<>();
        boolean hasFallbackGroups = false;
        for (Group group : groups) {
            AcademicCalendar calendar = academicCalendarService.findForGroup(group, startDate, semester).orElse(null);
            if (calendar == null) {
                hasFallbackGroups = true;
            } else {
                calendars.putIfAbsent(calendar.getId(), calendar);
            }
        }

        List<CalendarInfoResponse.CalendarInfoItem> items = new ArrayList<>();
        boolean anyTheory = false;
        String blockedReason = null;
        int studyWeeks = 16;
        for (AcademicCalendar calendar : calendars.values()) {
            List<LocalDate> allowed = academicCalendarService.allowedTheoryDates(calendar, startDate, endDate);
            boolean hasTheory = !allowed.isEmpty();
            if (hasTheory) anyTheory = true;
            if (!hasTheory && blockedReason == null) {
                blockedReason = academicCalendarService.blockedReason(calendar, startDate, endDate);
            }
            int weeks = academicCalendarService.studyWeeks(calendar);
            if (hasTheory) studyWeeks = weeks;
            LocalDate theoryStart = calendar.getPeriods().stream()
                    .filter(period -> period.getType() == CalendarPeriodType.THEORY)
                    .map(CalendarPeriod::getStartDate)
                    .filter(java.util.Objects::nonNull)
                    .min(LocalDate::compareTo)
                    .orElse(null);
            LocalDate theoryEnd = calendar.getPeriods().stream()
                    .filter(period -> period.getType() == CalendarPeriodType.THEORY)
                    .map(CalendarPeriod::getEndDate)
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(null);
            items.add(new CalendarInfoResponse.CalendarInfoItem(
                    calendar.getDirectionCode(), calendar.getCourse(), calendar.getSemester(),
                    calendar.getEducationForm(), weeks, theoryStart, theoryEnd,
                    hasTheory, hasTheory ? null : blockedReason));
        }

        boolean allowed = anyTheory || hasFallbackGroups;
        String message;
        if (!allowed) {
            message = "На выбранную неделю занятия не проводятся (" + (blockedReason == null ? "Не учебный период" : blockedReason) + ").";
        } else if (anyTheory) {
            message = "Выбранная неделя входит в период Теоретического обучения (" + studyWeeks
                    + " недель). Норма на преподавателя: 10 пар.";
        } else {
            message = "Учебный календарь не найден, используется стандартный расчёт по 16 учебным неделям. Норма на преподавателя: 10 пар.";
        }
        return new CalendarInfoResponse(allowed, message, studyWeeks, 10, taskCount, teacherCount, roomCount, items);
    }

    @Transactional
    public GeneratorResult generate(GeneratorRequest request) {
        String faculty = request.faculty() == null ? "" : request.faculty().trim();
        List<String> faculties = normalizeFilter(request.faculties(), request.faculty());
        String groupFilter = request.group() == null ? "" : request.group().trim();
        String studyForm = request.studyForm() == null ? "" : request.studyForm().trim();
        List<String> studyForms = normalizeFilter(request.studyForms(), request.studyForm());
        List<String> levels = normalizeFilter(request.levels(), request.level());
        Integer course = request.course();
        List<Integer> courses = normalizeCourses(request.courses(), request.course());
        LocalDate startDate = request.startDate() != null
                ? request.startDate()
                : (request.weekStart() == null ? LocalDate.now() : request.weekStart()).with(DayOfWeek.MONDAY);
        LocalDate endDate = request.endDate() != null ? request.endDate() : startDate.plusDays(6);
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Дата окончания не может быть раньше даты начала");
        }

        List<Group> groups = resolveGroups(faculties, groupFilter, request.groupIds(), studyForms, courses, levels);
        if (groups.isEmpty()) {
            throw new IllegalArgumentException("Не найдены группы для генерации");
        }

        boolean avoidTeacher = request.avoidTeacherConflicts();
        boolean avoidRoom = request.avoidRoomConflicts();
        boolean avoidGroup = request.avoidGroupConflicts();
        boolean respectRoomTypes = request.respectRoomTypes();
        boolean respectTeacherNorm = request.respectTeacherNorm();

        int semester = AcademicCalendarService.semesterFor(startDate);
        List<CurriculumEntry> curricula = buildCurricula(groups, semester);
        List<Teacher> teachers = teacherRepository.findAll();
        List<Room> rooms = resolveRooms(request.roomIds());
        Map<UUID, Set<UUID>> allowedRoomsByGroup = allowedRoomsByGroup(request.groupRoomBindings());
        Map<String, Set<Integer>> allowedPairsByStudyForm = allowedPairsByStudyForm(request.allowedPairsByStudyForm());
        List<TimeSlot> slots = timeSlotRepository.findAllByOrderByPairNumberAsc();
        if (curricula.isEmpty() || teachers.isEmpty() || rooms.isEmpty() || slots.isEmpty()) {
            return new GeneratorResult(0, 0, 0, List.of("Недостаточно данных для генерации"), "Недостаточно данных");
        }

        List<LocalDate> fallbackDays = buildDays(startDate, endDate);
        Map<UUID, GroupCalendar> groupCalendars = buildGroupCalendars(groups, startDate, endDate, semester, fallbackDays);
        List<LocalDate> days = groupCalendars.values().stream()
                .flatMap(context -> context.allowedDays().stream())
                .distinct()
                .sorted()
                .toList();
        if (days.isEmpty()) {
            String reason = groupCalendars.values().stream()
                    .map(GroupCalendar::calendar)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .map(calendar -> academicCalendarService.blockedReason(calendar, startDate, endDate))
                    .orElse("Не учебный период");
            throw new IllegalArgumentException("На выбранную неделю занятия не проводятся (" + reason + ").");
        }

        int versionNumber = scheduleVersionRepository.maxVersionNumberForPeriod(startDate, endDate) + 1;
        ScheduleVersion version = new ScheduleVersion();
        version.setVersionNumber(versionNumber);
        version.setPeriodStart(startDate);
        version.setPeriodEnd(endDate);
        version.setName("Версия " + versionNumber);
        version.setStatus(ScheduleStatus.DRAFT);
        version.setIsActive(false);
        version = scheduleVersionRepository.save(version);
        log.info("Генерация версии {} за период {}..{}: групп {}, ограничения пар {}, привязок аудиторий {}",
                version.getName(), startDate, endDate, groups.size(), allowedPairsByStudyForm, allowedRoomsByGroup.size());

        Map<String, Object> constraints = request.constraints() == null ? Map.of() : request.constraints();
        List<String> appliedConstraints = describeConstraints(constraints);
        if (!allowedRoomsByGroup.isEmpty()) {
            appliedConstraints.add("Закреплённые аудитории: " + describeRoomBindings(allowedRoomsByGroup, groups, rooms));
        }
        if (!allowedPairsByStudyForm.isEmpty()) {
            appliedConstraints.add("Пары по формам обучения: " + describeAllowedPairs(allowedPairsByStudyForm));
        }
        if (referenceScheduleService.hasReferenceData()) {
            appliedConstraints.add("Потоковые лекции по эталону");
            appliedConstraints.add("Пары преподавателя подряд");
            appliedConstraints.add("Спортзал для физической культуры");
        }
        List<String> unplacedConstraints = new ArrayList<>();

        boolean groupLecturesIntoStreams = request.groupLecturesIntoStreams();
        int maxPairsPerDayPerGroup = request.maxPairsPerDayPerGroup() == null || request.maxPairsPerDayPerGroup() <= 0 ? 5 : request.maxPairsPerDayPerGroup();

        Map<String, List<Teacher>> taskTeachers = buildTaskTeacherMap(curricula, teachers);
        List<Task> rawTasks = buildTasks(curricula, fallbackDays, taskTeachers, groupCalendars);
        MergeResult merged = mergeTasks(rawTasks, groupLecturesIntoStreams);
        List<Task> tasks = new ArrayList<>(merged.tasks());
        java.util.Random random = new java.util.Random(System.nanoTime());
        java.util.Collections.shuffle(tasks, random);
        tasks.sort(Comparator.comparing((Task t) -> t.lessonType() == LessonType.LECTURE ? 0 : 1));

        int capacity = days.size() * slots.size() * rooms.size();
        if (tasks.size() > capacity) {
            throw new IllegalArgumentException("Недостаточно аудиторий для генерации. Требуется минимум "
                    + (int) Math.ceil((double) tasks.size() / Math.max(1, days.size() * slots.size()))
                    + " аудиторий, в базе доступно " + rooms.size() + ". Задач: " + tasks.size() + ", слотов периода: " + (days.size() * slots.size())
                    + ", групп: " + groups.size() + ". Сузьте период или выберите конкретные группы/аудитории.");
        }

        Map<UUID, Integer> groupCapacity = new HashMap<>();
        for (Group group : groups) {
            GroupCalendar context = groupCalendars.get(group.getId());
            int allowedDays = context == null ? days.size() : context.allowedDays().size();
            int allowedSlotCount = allowedSlotsForGroups(List.of(group), slots, allowedPairsByStudyForm).size();
            groupCapacity.put(group.getId(), Math.max(1, allowedDays * allowedSlotCount));
        }
        Map<UUID, Integer> plannedPerGroup = new HashMap<>();
        Map<String, Integer> plannedPerGroupWeek = new HashMap<>();
        int weeklyGroupCapacity = maxPairsPerDayPerGroup * WEEKLY_STUDY_DAYS;
        String weeklyLimitReason = "Превышен лимит пар в день для группы (не более "
                + maxPairsPerDayPerGroup + " пар в день, " + weeklyGroupCapacity + " в неделю)";
        List<Task> limitedTasks = new ArrayList<>();
        Map<String, Integer> unplacedReasons = new LinkedHashMap<>();
        for (Task task : tasks) {
            boolean overflowed = false;
            Set<LocalDate> taskWeeks = task.allowedDays().stream()
                    .map(date -> date.with(DayOfWeek.MONDAY))
                    .collect(java.util.stream.Collectors.toSet());
            String weekKey = taskWeeks.size() == 1 ? taskWeeks.iterator().next().toString() : null;
            for (Group g : task.groups()) {
                int count = plannedPerGroup.getOrDefault(g.getId(), 0);
                if (count >= groupCapacity.getOrDefault(g.getId(), 1)) {
                    overflowed = true;
                    unplacedReasons.merge("Превышена вместимость периода для группы", task.groups().size(), Integer::sum);
                    log.warn("Пара не размещена: {} ({}), {} — превышена вместимость периода ({}/{})",
                            task.subject().getName(), g.getName(), task.lessonType(), count,
                            groupCapacity.getOrDefault(g.getId(), 1));
                    break;
                }
                if (weekKey != null) {
                    int weekCount = plannedPerGroupWeek.getOrDefault(g.getId() + "|" + weekKey, 0);
                    if (weekCount >= weeklyGroupCapacity) {
                        overflowed = true;
                        unplacedReasons.merge(weeklyLimitReason, task.groups().size(), Integer::sum);
                        log.warn("Пара не размещена: {} ({}), {} — превышен лимит пар в день для группы "
                                        + "(неделя {}: {}/{} пар)",
                                task.subject().getName(), g.getName(), task.lessonType(), weekKey,
                                weekCount, weeklyGroupCapacity);
                        break;
                    }
                }
            }
            if (overflowed) continue;
            for (Group g : task.groups()) {
                plannedPerGroup.merge(g.getId(), 1, Integer::sum);
                if (weekKey != null) {
                    plannedPerGroupWeek.merge(g.getId() + "|" + weekKey, 1, Integer::sum);
                }
            }
            limitedTasks.add(task);
        }
        tasks = limitedTasks;

        Set<String> busyTeacher = new HashSet<>();
        Set<String> busyRoom = new HashSet<>();
        Set<String> busyGroup = new HashSet<>();
        Map<String, Integer> groupDayCount = new HashMap<>();
        Map<String, Set<Integer>> teacherDaySlots = new HashMap<>();
        List<ScheduleEntry> generated = new ArrayList<>();
        List<String> unplaced = new ArrayList<>();

        for (Task task : tasks) {
            Placement placement = tryPlaceTask(task, slots, teachers, rooms, allowedRoomsByGroup, allowedPairsByStudyForm,
                    avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, respectTeacherNorm, maxPairsPerDayPerGroup, constraints, false,
                    busyTeacher, busyRoom, busyGroup, groupDayCount, teacherDaySlots, generated);
            if (placement == null) {
                placement = tryPlaceTask(task, slots, teachers, rooms, allowedRoomsByGroup, allowedPairsByStudyForm,
                        avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, respectTeacherNorm, maxPairsPerDayPerGroup, constraints, true,
                        busyTeacher, busyRoom, busyGroup, groupDayCount, teacherDaySlots, generated);
                if (placement != null) {
                    unplacedConstraints.add(task.subject().getName() + " (" + task.group().getName() + "): мягкое ограничение ослаблено");
                }
            }
            if (placement == null) {
                String reason = diagnoseUnplacedReason(task, slots, teachers, rooms, allowedRoomsByGroup, allowedPairsByStudyForm,
                        avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, respectTeacherNorm, maxPairsPerDayPerGroup, constraints,
                        busyTeacher, busyRoom, busyGroup, groupDayCount);
                unplacedReasons.merge(reason, 1, Integer::sum);
                String groupsText = task.groups().stream().map(Group::getName).distinct()
                        .collect(java.util.stream.Collectors.joining(", "));
                log.warn("Пара не размещена: {} ({}), {} — {}", task.subject().getName(),
                        groupsText, task.lessonType(), reason);
                unplaced.add(task.subject().getName() + " (" + groupsText + ", " + task.lessonType() + ") — " + reason);
            }
        }

        for (ScheduleEntry entry : generated) {
            entry.setVersion(version);
        }
        scheduleEntryRepository.saveAll(generated);
        String message = "✅ Расписание сгенерировано в версии «" + version.getName() + "». Пар: " + generated.size()
                + ". Объединено в потоки: " + merged.mergedCount() + ". Жестких конфликтов: 0. Учтено пожеланий: " + appliedConstraints.size() + ".";
        if (!unplacedConstraints.isEmpty()) {
            message += " Учтено не всех пожеланий: " + unplacedConstraints.size() + ".";
        }
        GeneratorResult result = new GeneratorResult(generated.size(), 0, unplaced.size(), unplaced, message,
                appliedConstraints, unplacedConstraints, version.getId(), version.getName(), merged.mergedCount(), unplacedReasons);
        try {
            version.setGenerationReport(objectMapper.writeValueAsString(result));
            scheduleVersionRepository.save(version);
        } catch (Exception ex) {
            log.warn("Не удалось сохранить отчёт генерации для версии {}", version.getId(), ex);
        }
        return result;
    }

    static int planSemesterFor(Group group, int calendarSemester) {
        int course = group.getCourse() == null || group.getCourse() < 1 ? 1 : group.getCourse();
        return Math.max(1, course * 2 - (calendarSemester == 1 ? 1 : 0));
    }

    List<CurriculumEntry> buildCurricula(List<Group> groups, int calendarSemester) {
        List<CurriculumEntry> result = new ArrayList<>();
        for (Group group : groups) {
            List<CurriculumEntry> legacy = curriculumRepository.findByGroupIdOrderBySubjectNameAsc(group.getId());
            if (!legacy.isEmpty()) {
                result.addAll(legacy);
                continue;
            }
            CurriculumPlan plan = group.getCurriculumPlan();
            if (plan == null || plan.getItems().isEmpty()) {
                continue;
            }
            int planSemester = planSemesterFor(group, calendarSemester);
            boolean hasSemesters = plan.getItems().stream().anyMatch(item -> item.getSemester() != null);
            List<CurriculumPlanItem> items = hasSemesters
                    ? plan.getItems().stream().filter(item -> Integer.valueOf(planSemester).equals(item.getSemester())).toList()
                    : plan.getItems();
            Map<String, PlanHours> hoursBySubject = new LinkedHashMap<>();
            for (CurriculumPlanItem item : items) {
                String name = item.getSubjectName() == null ? "" : item.getSubjectName().trim();
                if (name.isEmpty()) continue;
                PlanHours hours = hoursBySubject.computeIfAbsent(name, ignored -> new PlanHours());
                hours.total += value(item.getTotalHours());
                hours.lecture += value(item.getLectureHours());
                hours.practice += value(item.getPracticeHours()) + value(item.getLabHours());
            }
            for (Map.Entry<String, PlanHours> entry : hoursBySubject.entrySet()) {
                PlanHours hours = entry.getValue();
                if (hours.total <= 0 && hours.lecture <= 0 && hours.practice <= 0) continue;
                Subject subject = subjectRepository.findByName(entry.getKey()).orElseGet(() -> {
                    Subject created = new Subject();
                    created.setName(entry.getKey());
                    return subjectRepository.save(created);
                });
                CurriculumEntry curriculum = new CurriculumEntry();
                curriculum.setGroup(group);
                curriculum.setSubject(subject);
                curriculum.setTotalHours(hours.total);
                curriculum.setLectureHours(hours.lecture);
                curriculum.setPracticeHours(hours.practice);
                result.add(curriculum);
            }
        }
        return result;
    }

    private Map<UUID, GroupCalendar> buildGroupCalendars(List<Group> groups, LocalDate startDate,
                                                          LocalDate endDate, int semester,
                                                          List<LocalDate> fallbackDays) {
        Map<UUID, GroupCalendar> result = new HashMap<>();
        for (Group group : groups) {
            AcademicCalendar calendar = academicCalendarService.findForGroup(group, startDate, semester).orElse(null);
            if (calendar == null) {
                result.put(group.getId(), new GroupCalendar(null, fallbackDays, 16, Map.of()));
                continue;
            }
            List<LocalDate> allowedDays = academicCalendarService.allowedTheoryDates(calendar, startDate, endDate);
            List<LocalDate> weekStarts = academicCalendarService.theoryWeekStarts(calendar);
            Map<LocalDate, Integer> weekNumbers = new HashMap<>();
            for (int i = 0; i < weekStarts.size(); i++) {
                weekNumbers.put(weekStarts.get(i), i + 1);
            }
            result.put(group.getId(), new GroupCalendar(
                    calendar, allowedDays, Math.max(1, weekStarts.size()), weekNumbers));
        }
        return result;
    }

    private int value(Integer value) {
        return value == null ? 0 : Math.max(0, value);
    }

    private record MergeResult(List<Task> tasks, int mergedCount) {}

    private List<Task> buildTasks(List<CurriculumEntry> curricula, List<LocalDate> fallbackDays,
                                  Map<String, List<Teacher>> taskTeachers,
                                  Map<UUID, GroupCalendar> groupCalendars) {
        List<Task> tasks = new ArrayList<>();
        int fallbackWeeks = Math.max(1, (int) Math.ceil(fallbackDays.size() / 6.0));
        for (CurriculumEntry c : curricula) {
            if (c.getGroup() == null || c.getSubject() == null) continue;
            List<Teacher> candidates = taskTeachers.getOrDefault(
                    taskTeacherKey(c.getGroup().getId(), c.getSubject().getId()), List.of());
            GroupCalendar context = groupCalendars.get(c.getGroup().getId());
            if (context == null || context.allowedDays().isEmpty()) continue;

            if (context.calendar() == null) {
                int lecturePairs = hoursToPairsForPeriod(c.getLectureHours(), fallbackWeeks);
                int practicePairs = hoursToPairsForPeriod(c.getPracticeHours(), fallbackWeeks);
                int totalPairs = hoursToPairsForPeriod(c.getTotalHours(), fallbackWeeks);
                boolean hasExplicitSplit = c.getLectureHours() != null || c.getPracticeHours() != null;
                int remaining = hasExplicitSplit ? 0 : Math.max(0, totalPairs - lecturePairs - practicePairs);
                addTasks(tasks, c, candidates, LessonType.LECTURE, lecturePairs, fallbackDays, "FB");
                addTasks(tasks, c, candidates, LessonType.PRACTICE, practicePairs, fallbackDays, "FB");
                addTasks(tasks, c, candidates, LessonType.PRACTICE, remaining, fallbackDays, "FBREM");
                continue;
            }

            int totalPairs = pairCount(c.getTotalHours());
            int lecturePairs = pairCount(c.getLectureHours());
            int practicePairs = pairCount(c.getPracticeHours());
            boolean hasExplicitSplit = c.getLectureHours() != null || c.getPracticeHours() != null;
            if (totalPairs <= 0) totalPairs = lecturePairs + practicePairs;
            if (lecturePairs > totalPairs) lecturePairs = totalPairs;
            if (practicePairs > totalPairs - lecturePairs) practicePairs = totalPairs - lecturePairs;

            Map<LocalDate, List<LocalDate>> weekDates = new LinkedHashMap<>();
            for (LocalDate date : context.allowedDays()) {
                weekDates.computeIfAbsent(date.with(DayOfWeek.MONDAY), ignored -> new ArrayList<>()).add(date);
            }
            for (Map.Entry<LocalDate, List<LocalDate>> week : weekDates.entrySet()) {
                Integer weekNumber = context.weekNumbers().get(week.getKey());
                if (weekNumber == null) continue;
                List<LocalDate> dates = week.getValue().stream().sorted().toList();
                int totalWeekly = academicCalendarService.allocatedPairs(totalPairs, context.studyWeeks(), weekNumber);
                int lectureWeekly = Math.min(totalWeekly,
                        academicCalendarService.allocatedPairs(lecturePairs, context.studyWeeks(), weekNumber));
                int practiceWeekly = hasExplicitSplit
                        ? Math.min(Math.max(0, totalWeekly - lectureWeekly),
                                academicCalendarService.allocatedPairs(practicePairs, context.studyWeeks(), weekNumber))
                        : Math.max(0, totalWeekly - lectureWeekly);
                String prefix = "CAL|" + weekNumber;
                addTasks(tasks, c, candidates, LessonType.LECTURE, lectureWeekly, dates, prefix + "|LEC");
                addTasks(tasks, c, candidates, LessonType.PRACTICE, practiceWeekly, dates, prefix + "|PR");
            }
        }
        return tasks;
    }

    private void addTasks(List<Task> tasks, CurriculumEntry curriculum, List<Teacher> candidates,
                          LessonType type, int count, List<LocalDate> allowedDays, String keyPrefix) {
        for (int i = 0; i < count; i++) {
            tasks.add(new Task(List.of(curriculum.getGroup()), curriculum.getSubject(), type,
                    candidates, keyPrefix + "|" + i, allowedDays));
        }
    }

    private MergeResult mergeTasks(List<Task> rawTasks, boolean groupLecturesIntoStreams) {
        if (!groupLecturesIntoStreams) return new MergeResult(rawTasks, 0);
        Map<String, List<Task>> byKey = new LinkedHashMap<>();
        for (Task task : rawTasks) {
            String teacherKey = (task.candidates() == null || task.candidates().isEmpty())
                    ? "no-teacher"
                    : task.candidates().get(0).getId().toString();
            String datesKey = task.allowedDays().stream().map(LocalDate::toString)
                    .collect(java.util.stream.Collectors.joining(","));
            String key = task.lessonType() + "|" + (task.subject() == null ? "" : task.subject().getId())
                    + "|" + teacherKey + "|" + datesKey;
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(task);
        }
        List<Task> merged = new ArrayList<>();
        int mergedCount = 0;
        for (List<Task> bucket : byKey.values()) {
            if (bucket.isEmpty()) continue;
            if (bucket.get(0).lessonType() != LessonType.LECTURE || bucket.size() == 1) {
                merged.addAll(bucket);
                continue;
            }
            Map<String, List<Task>> byOccurrence = new LinkedHashMap<>();
            for (Task task : bucket) {
                byOccurrence.computeIfAbsent(task.taskKey(), ignored -> new ArrayList<>()).add(task);
            }
            for (List<Task> sameOccurrence : byOccurrence.values()) {
                if (sameOccurrence.size() == 1) {
                    merged.add(sameOccurrence.get(0));
                    continue;
                }
                List<Group> groups = sameOccurrence.stream()
                        .flatMap(t -> t.groups().stream())
                        .distinct()
                        .toList();
                Task first = sameOccurrence.get(0);
                merged.add(new Task(groups, first.subject(), first.lessonType(), first.candidates(),
                        first.taskKey(), first.allowedDays()));
                mergedCount += sameOccurrence.size() - 1;
            }
        }
        return new MergeResult(merged, mergedCount);
    }

    private int pairCount(Integer hours) {
        if (hours == null || hours <= 0) return 0;
        return Math.max(0, (int) Math.ceil(hours / 2.0));
    }

    private int hoursToPairsForPeriod(Integer hours, int weeks) {
        if (hours == null || hours <= 0) return 0;
        // Учебные часы обычно академические (45 мин), пара = 2 академических часа.
        double pairsPerWeek = (hours / 2.0) / 16.0; // 16 учебных недель в семестре
        double total = pairsPerWeek * weeks;
        if (total < 0.2) return 0;
        return Math.max(1, (int) Math.ceil(total));
    }

    private Map<String, List<Teacher>> buildTaskTeacherMap(List<CurriculumEntry> curricula, List<Teacher> teachers) {
        Map<UUID, List<Teacher>> bySubject = new HashMap<>();
        List<UUID> subjectIds = curricula.stream()
                .map(entry -> entry.getSubject() == null ? null : entry.getSubject().getId())
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (!subjectIds.isEmpty()) {
            for (var mapping : teacherSubjectRepository.findBySubjectIdIn(subjectIds)) {
                if (mapping.getSubject() == null || mapping.getSubject().getId() == null
                        || mapping.getTeacher() == null || mapping.getTeacher().getId() == null) {
                    continue;
                }
                bySubject.computeIfAbsent(mapping.getSubject().getId(), key -> new ArrayList<>()).add(mapping.getTeacher());
            }
        }

        Map<String, List<Teacher>> out = new HashMap<>();
        for (CurriculumEntry c : curricula) {
            List<Teacher> candidates = c.getSubject() == null
                    ? List.of()
                    : bySubject.getOrDefault(c.getSubject().getId(), List.of());
            if (candidates.isEmpty() && c.getSubject() != null && c.getGroup() != null) {
                Set<String> refKeys = referenceScheduleService.teacherKeysForGroupSubject(
                        c.getGroup().getName(), c.getSubject().getName());
                if (refKeys.isEmpty()) {
                    refKeys = referenceScheduleService.teacherKeysForSubject(c.getSubject().getName());
                }
                if (!refKeys.isEmpty()) {
                    final Set<String> keys = refKeys;
                    candidates = teachers.stream()
                            .filter(t -> keys.contains(ReferenceScheduleService.teacherKey(t)))
                            .toList();
                }
            }
            if (candidates.isEmpty()) {
                String subjectName = c.getSubject() == null || c.getSubject().getName() == null
                        ? ""
                        : c.getSubject().getName().toLowerCase(Locale.ROOT);
                candidates = teachers.stream()
                        .filter(t -> matchesTeacher(subjectName, t))
                        .toList();
            }
            if (candidates.isEmpty()) {
                candidates = teachers;
            }
            out.put(taskTeacherKey(c.getGroup().getId(), c.getSubject().getId()), candidates);
        }
        return out;
    }

    private String taskTeacherKey(UUID groupId, UUID subjectId) {
        return groupId + "|" + subjectId;
    }

    private boolean matchesTeacher(String subject, Teacher teacher) {
        String dept = ((teacher.getDepartment() == null ? "" : teacher.getDepartment()) + " " +
                teacher.getLastName() + " " + teacher.getFirstName()).toLowerCase();
        if (subject.contains("матем")) return dept.contains("матем");
        if (subject.contains("истор")) return dept.contains("истор");
        if (subject.contains("эконом")) return dept.contains("эконом");
        if (subject.contains("иностран") || subject.contains("англ")) return dept.contains("иностран");
        if (subject.contains("физичес") || subject.contains("спорт")) return dept.contains("физ");
        if (subject.contains("прав")) return dept.contains("прав") || dept.contains("юрид");
        return false;
    }

    private boolean roomMatches(Subject subject, LessonType type, Room room) {
        String s = subject.getName().toLowerCase();
        String r = ((room.getNumber() == null ? "" : room.getNumber()) + " " + (room.getBuilding() == null ? "" : room.getBuilding())).toLowerCase();
        if (s.contains("физичес") || s.contains("спорт")) return r.contains("спорт") || r.contains("зал");
        return true;
    }

    private List<Group> resolveGroups(List<String> faculties, String groupFilter, List<java.util.UUID> groupIds,
                                      List<String> studyForms, List<Integer> courses, List<String> levels) {
        return groupRepository.findAll().stream()
                .filter(group -> groupIds == null || groupIds.isEmpty() || groupIds.contains(group.getId()))
                .filter(group -> faculties.isEmpty() || faculties.stream().anyMatch(v -> "ALL".equalsIgnoreCase(v) || equalsName(group.getFaculty(), v)))
                .filter(group -> studyForms.isEmpty() || studyForms.stream().anyMatch(v -> "ALL".equalsIgnoreCase(v) || equalsName(group.getStudyForm(), v)))
                .filter(group -> levels.isEmpty() || levels.stream().anyMatch(v -> "ALL".equalsIgnoreCase(v) || equalsName(group.getEducationLevel(), v)))
                .filter(group -> courses.isEmpty() || (group.getCourse() != null && courses.contains(group.getCourse())))
                .filter(group -> groupFilter.isBlank() || "ALL".equalsIgnoreCase(groupFilter)
                        || equalsName(group.getName(), groupFilter))
                .sorted(Comparator.comparing(Group::getName))
                .toList();
    }

    private List<Room> resolveRooms(List<java.util.UUID> roomIds) {
        if (roomIds == null || roomIds.isEmpty()) {
            return roomRepository.findAll();
        }
        return roomRepository.findAllById(roomIds);
    }

    private Map<String, Set<Integer>> allowedPairsByStudyForm(Map<String, List<Integer>> raw) {
        Map<String, Set<Integer>> result = new HashMap<>();
        if (raw == null) return result;
        for (Map.Entry<String, List<Integer>> entry : raw.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) continue;
            Set<Integer> pairs = new HashSet<>();
            for (Integer pair : entry.getValue()) {
                if (pair != null && pair > 0) pairs.add(pair);
            }
            if (!pairs.isEmpty()) result.put(normalizeStudyForm(entry.getKey()), pairs);
        }
        return result;
    }

    private List<TimeSlot> allowedSlotsForTask(Task task, List<TimeSlot> slots,
                                               Map<String, Set<Integer>> allowedPairsByStudyForm) {
        return allowedSlotsForGroups(task.groups(), slots, allowedPairsByStudyForm);
    }

    static List<TimeSlot> allowedSlotsForGroups(List<Group> groups, List<TimeSlot> slots,
                                                Map<String, Set<Integer>> allowedPairsByStudyForm) {
        if (allowedPairsByStudyForm == null || allowedPairsByStudyForm.isEmpty()) return slots;
        Set<Integer> allowed = null;
        for (Group group : groups) {
            Set<Integer> groupPairs = allowedPairsByStudyForm.get(normalizeStudyForm(group.getStudyForm()));
            if (groupPairs == null || groupPairs.isEmpty()) continue;
            if (allowed == null) {
                allowed = new HashSet<>(groupPairs);
            } else {
                allowed.retainAll(groupPairs);
            }
        }
        if (allowed == null) return slots;
        Set<Integer> finalAllowed = allowed;
        return slots.stream().filter(slot -> finalAllowed.contains(slot.getPairNumber())).toList();
    }

    static String normalizeStudyForm(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private Map<UUID, Set<UUID>> allowedRoomsByGroup(List<GeneratorRequest.GroupRoomBinding> bindings) {
        Map<UUID, Set<UUID>> result = new HashMap<>();
        if (bindings == null) return result;
        for (GeneratorRequest.GroupRoomBinding binding : bindings) {
            if (binding == null || binding.getGroupIds() == null || binding.getGroupIds().isEmpty()
                    || binding.getRoomIds() == null || binding.getRoomIds().isEmpty()) {
                continue;
            }
            for (UUID groupId : binding.getGroupIds()) {
                if (groupId == null) continue;
                result.computeIfAbsent(groupId, ignored -> new HashSet<>()).addAll(binding.getRoomIds());
            }
        }
        return result;
    }

    private List<Room> allowedRoomsForTask(Task task, List<Room> rooms, Map<UUID, Set<UUID>> allowedRoomsByGroup) {
        return allowedRoomsForGroups(task.groups(), rooms, allowedRoomsByGroup);
    }

    private String describeRoomBindings(Map<UUID, Set<UUID>> bindings, List<Group> groups, List<Room> rooms) {
        Map<UUID, String> groupNames = groups.stream()
                .collect(java.util.stream.Collectors.toMap(Group::getId, Group::getName));
        Map<UUID, String> roomNumbers = rooms.stream()
                .collect(java.util.stream.Collectors.toMap(Room::getId, Room::getNumber));
        return bindings.entrySet().stream()
                .sorted(Comparator.comparing(entry -> groupNames.getOrDefault(entry.getKey(), ""),
                        String.CASE_INSENSITIVE_ORDER))
                .map(entry -> groupNames.getOrDefault(entry.getKey(), entry.getKey().toString()) + ": "
                        + entry.getValue().stream()
                        .map(roomId -> roomNumbers.getOrDefault(roomId, roomId.toString()))
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .collect(java.util.stream.Collectors.joining(", ")))
                .collect(java.util.stream.Collectors.joining("; "));
    }

    private String describeAllowedPairs(Map<String, Set<Integer>> allowedPairsByStudyForm) {
        return allowedPairsByStudyForm.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + ": " + entry.getValue().stream()
                        .sorted()
                        .map(String::valueOf)
                        .collect(java.util.stream.Collectors.joining(", ")))
                .collect(java.util.stream.Collectors.joining("; "));
    }

    static List<Room> allowedRoomsForGroups(List<Group> groups, List<Room> rooms,
                                            Map<UUID, Set<UUID>> allowedRoomsByGroup) {
        if (allowedRoomsByGroup == null || allowedRoomsByGroup.isEmpty()) return rooms;
        Set<UUID> allowed = null;
        for (Group group : groups) {
            Set<UUID> groupRooms = allowedRoomsByGroup.get(group.getId());
            if (groupRooms == null || groupRooms.isEmpty()) continue;
            if (allowed == null) {
                allowed = new HashSet<>(groupRooms);
            } else {
                allowed.retainAll(groupRooms);
            }
        }
        if (allowed == null) return rooms;
        Set<UUID> finalAllowed = allowed;
        return rooms.stream().filter(room -> finalAllowed.contains(room.getId())).toList();
    }

    private List<String> normalizeFilter(List<String> values, String single) {
        List<String> result = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    for (String part : value.split(",")) {
                        if (!part.isBlank()) result.add(part.trim());
                    }
                }
            }
        }
        if (result.isEmpty() && single != null && !single.isBlank()) {
            for (String part : single.split(",")) {
                if (!part.isBlank()) result.add(part.trim());
            }
        }
        return result;
    }

    private List<Integer> normalizeCourses(List<Integer> values, Integer single) {
        List<Integer> result = new ArrayList<>();
        if (values != null) {
            for (Integer value : values) {
                if (value != null) result.add(value);
            }
        }
        if (result.isEmpty() && single != null) result.add(single);
        return result;
    }

    private static final class PlanHours {
        private int total;
        private int lecture;
        private int practice;
    }

    private List<LocalDate> buildDays(LocalDate start, LocalDate end) {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SUNDAY) days.add(d);
        }
        return days;
    }

    private Placement tryPlaceTask(Task task, List<TimeSlot> slots,
                                   List<Teacher> allTeachers,
                                   List<Room> rooms, Map<UUID, Set<UUID>> allowedRoomsByGroup,
                                   Map<String, Set<Integer>> allowedPairsByStudyForm,
                                   boolean avoidTeacher, boolean avoidRoom,
                                   boolean avoidGroup, boolean respectRoomTypes, boolean respectTeacherNorm,
                                   int maxPairsPerDayPerGroup,
                                   Map<String, Object> constraints,
                                   boolean relaxSoft, Set<String> busyTeacher, Set<String> busyRoom,
                                   Set<String> busyGroup, Map<String, Integer> groupDayCount,
                                   Map<String, Set<Integer>> teacherDaySlots, List<ScheduleEntry> generated) {
        List<LocalDate> days = task.allowedDays();
        java.util.Random random = new java.util.Random(System.nanoTime());
        List<Teacher> candidates = new ArrayList<>(task.candidates() == null || task.candidates().isEmpty() ? allTeachers : task.candidates());
        java.util.Collections.shuffle(candidates, random);
        candidates.sort(Comparator.comparingInt((Teacher t) -> teacherLoad(t, busyTeacher)));
        List<Room> orderedRooms = orderRooms(task, allowedRoomsForTask(task, rooms, allowedRoomsByGroup), random);
        List<TimeSlot> taskSlots = allowedSlotsForTask(task, slots, allowedPairsByStudyForm);
        List<LocalDate> shuffledDays = new ArrayList<>(days);
        java.util.Collections.shuffle(shuffledDays, random);
        List<LocalDate> orderedDays = orderDays(shuffledDays, task);

        for (LocalDate day : orderedDays) {
            if (violatesMaxPairsPerDay(task, day, groupDayCount, maxPairsPerDayPerGroup)) continue;
            if (violatesMaxLessonsPerDay(task, day, constraints, relaxSoft, groupDayCount)) continue;
            for (Teacher teacher : candidates) {
                if (violatesAvoidTeacherOnDay(teacher, day, constraints, relaxSoft)) continue;
                if (respectTeacherNorm && teacherWeeklyOverloaded(teacher, busyTeacher, days, 10)) continue;
                List<TimeSlot> shuffledSlots = new ArrayList<>(taskSlots);
                java.util.Collections.shuffle(shuffledSlots, random);
                List<TimeSlot> orderedSlots = orderSlots(shuffledSlots, task, teacher, day, teacherDaySlots, relaxSoft);
                for (TimeSlot slot : orderedSlots) {
                    String slotKey = day + "|" + slot.getId();
                    if (avoidGroup && anyGroupBusy(task, busyGroup, slotKey)) continue;
                    if (violatesSubjectTimePreference(task, slot, constraints, relaxSoft)) continue;
                    if (avoidTeacher && busyTeacher.contains(slotKey + "|" + teacher.getId())) continue;
                    for (Room room : orderedRooms) {
                        if (respectRoomTypes && !roomMatches(task.subject(), task.lessonType(), room)) continue;
                        if (violatesRoomTypePreference(task, room, constraints, relaxSoft)) continue;
                        if (avoidRoom && busyRoom.contains(slotKey + "|" + room.getId())) continue;

                        for (Group group : task.groups()) {
                            generated.add(createEntry(day, slot, group, task.subject(), teacher, room, task.lessonType()));
                            busyGroup.add(slotKey + "|" + group.getId());
                            groupDayCount.merge(day + "|" + group.getId(), 1, Integer::sum);
                        }
                        busyTeacher.add(slotKey + "|" + teacher.getId());
                        busyRoom.add(slotKey + "|" + room.getId());
                        teacherDaySlots.computeIfAbsent(day + "|" + teacher.getId(), ignored -> new HashSet<>())
                                .add(slot.getPairNumber());
                        return new Placement(day, slot, teacher, room);
                    }
                }
            }
        }
        return null;
    }

    private boolean anyGroupBusy(Task task, Set<String> busyGroup, String slotKey) {
        for (Group group : task.groups()) {
            if (busyGroup.contains(slotKey + "|" + group.getId())) return true;
        }
        return false;
    }

    private boolean violatesMaxPairsPerDay(Task task, LocalDate day, Map<String, Integer> groupDayCount,
                                           int maxPairsPerDayPerGroup) {
        if (maxPairsPerDayPerGroup <= 0) return false;
        for (Group group : task.groups()) {
            int current = groupDayCount.getOrDefault(day + "|" + group.getId(), 0);
            if (current >= maxPairsPerDayPerGroup) return true;
        }
        return false;
    }

    private String diagnoseUnplacedReason(Task task, List<TimeSlot> slots,
                                          List<Teacher> allTeachers, List<Room> rooms,
                                          Map<UUID, Set<UUID>> allowedRoomsByGroup,
                                          Map<String, Set<Integer>> allowedPairsByStudyForm,
                                          boolean avoidTeacher, boolean avoidRoom, boolean avoidGroup,
                                          boolean respectRoomTypes, boolean respectTeacherNorm,
                                          int maxPairsPerDayPerGroup,
                                          Map<String, Object> constraints,
                                          Set<String> busyTeacher, Set<String> busyRoom,
                                          Set<String> busyGroup, Map<String, Integer> groupDayCount) {
        List<LocalDate> days = task.allowedDays();
        List<Teacher> candidates = task.candidates() == null || task.candidates().isEmpty()
                ? allTeachers
                : task.candidates();
        if (candidates.isEmpty()) return "Нет свободного преподавателя";

        List<TimeSlot> taskSlots = allowedSlotsForTask(task, slots, allowedPairsByStudyForm);
        if (taskSlots.isEmpty()) return "Нет разрешённых пар для формы обучения";

        List<Room> taskRooms = allowedRoomsForTask(task, rooms, allowedRoomsByGroup);
        if (taskRooms.isEmpty()) return "Нет аудитории, разрешённой для группы";
        List<Room> matchingRooms = taskRooms.stream()
                .filter(room -> !respectRoomTypes || roomMatches(task.subject(), task.lessonType(), room))
                .toList();
        if (matchingRooms.isEmpty()) return "Нет свободной аудитории нужного типа";

        boolean anyGroupFree = false;
        boolean anyTeacherFree = false;
        boolean anyRoomFree = false;
        boolean blockedByTeacherNorm = false;
        boolean blockedByDayLimit = false;
        boolean hasAvailableDay = false;

        for (LocalDate day : days) {
            if (violatesMaxPairsPerDay(task, day, groupDayCount, maxPairsPerDayPerGroup)) {
                blockedByDayLimit = true;
                continue;
            }
            hasAvailableDay = true;
            for (TimeSlot slot : taskSlots) {
                String slotKey = day + "|" + slot.getId();
                if (avoidGroup && anyGroupBusy(task, busyGroup, slotKey)) continue;
                anyGroupFree = true;
                for (Teacher teacher : candidates) {
                    if (respectTeacherNorm && teacherWeeklyOverloaded(teacher, busyTeacher, days, 10)) {
                        blockedByTeacherNorm = true;
                        continue;
                    }
                    if (avoidTeacher && busyTeacher.contains(slotKey + "|" + teacher.getId())) continue;
                    anyTeacherFree = true;
                    boolean roomFreeOnSlot = false;
                    for (Room room : matchingRooms) {
                        if (avoidRoom && busyRoom.contains(slotKey + "|" + room.getId())) continue;
                        roomFreeOnSlot = true;
                        anyRoomFree = true;
                    }
                    if (roomFreeOnSlot) return "Ограничения расписания";
                }
            }
        }

        if (!hasAvailableDay && blockedByDayLimit) return "Превышен лимит пар в день для группы";
        if (!anyGroupFree) return "Нет свободного времени у группы";
        if (!anyTeacherFree) {
            return blockedByTeacherNorm ? "Превышен лимит нагрузки преподавателя" : "Нет свободного преподавателя";
        }
        if (!anyRoomFree) return "Нет свободной аудитории";
        return "Ограничения расписания";
    }

    private ScheduleEntry createEntry(LocalDate day, TimeSlot slot, Group group, Subject subject,
                                      Teacher teacher, Room room, LessonType lessonType) {
        ScheduleEntry entry = new ScheduleEntry();
        entry.setDate(day);
        entry.setTimeSlot(slot);
        entry.setGroup(group);
        entry.setSubject(subject);
        entry.setTeacher(teacher);
        entry.setRoom(room);
        entry.setLessonType(lessonType);
        entry.setStatus(ScheduleStatus.DRAFT);
        return entry;
    }

    private List<LocalDate> orderDays(List<LocalDate> days, Task task) {
        Set<java.time.DayOfWeek> preferred = referenceScheduleService.preferredDays(
                task.group().getName(), task.subject().getName());
        if (preferred.isEmpty()) return days;
        return days.stream()
                .sorted(Comparator
                        .comparingInt((LocalDate day) -> preferred.contains(day.getDayOfWeek()) ? 0 : 1))
                .toList();
    }

    private List<TimeSlot> orderSlots(List<TimeSlot> slots, Task task, Teacher teacher, LocalDate day,
                                      Map<String, Set<Integer>> teacherDaySlots, boolean relaxSoft) {
        Set<Integer> preferred = referenceScheduleService.preferredSlots(
                task.group().getName(), task.subject().getName());
        Set<Integer> taken = relaxSoft
                ? Set.of()
                : teacherDaySlots.getOrDefault(day + "|" + teacher.getId(), Set.of());
        if (preferred.isEmpty() && taken.isEmpty()) return slots;
        return slots.stream()
                .sorted(Comparator
                        .comparingInt((TimeSlot slot) -> {
                            int pair = slot.getPairNumber() == null ? 0 : slot.getPairNumber();
                            return preferred.contains(pair) ? 0 : 1;
                        })
                        .thenComparingInt((TimeSlot slot) -> {
                            int pair = slot.getPairNumber() == null ? 0 : slot.getPairNumber();
                            return taken.contains(pair - 1) || taken.contains(pair + 1) ? 0 : 1;
                        }))
                .toList();
    }

    private List<Room> orderRooms(Task task, List<Room> rooms, java.util.Random random) {
        boolean sport = isSportSubject(task.subject());
        List<Room> shuffled = new ArrayList<>(rooms);
        java.util.Collections.shuffle(shuffled, random);
        shuffled.sort(Comparator.comparingInt(room -> {
            boolean gym = isGym(room);
            if (sport) return gym ? 0 : 1;
            return gym ? 1 : 0;
        }));
        return shuffled;
    }

    private boolean isSportSubject(Subject subject) {
        String value = subject.getName() == null ? "" : subject.getName().toLowerCase();
        return value.contains("физичес") || value.contains("спорт") || value.contains("физкультур");
    }

    private boolean isGym(Room room) {
        String value = ((room.getNumber() == null ? "" : room.getNumber()) + " "
                + (room.getBuilding() == null ? "" : room.getBuilding())).toLowerCase();
        return value.contains("спорт") || value.contains("зал");
    }

    private int teacherLoad(Teacher teacher, Set<String> busyTeacher) {
        String suffix = "|" + teacher.getId();
        int count = 0;
        for (String key : busyTeacher) {
            if (key.endsWith(suffix)) count++;
        }
        return count;
    }

    private boolean teacherWeeklyOverloaded(Teacher teacher, Set<String> busyTeacher, List<LocalDate> days, int defaultMax) {
        int max = teacher.getMaxPairsPerWeek() == null || teacher.getMaxPairsPerWeek() <= 0 ? defaultMax : teacher.getMaxPairsPerWeek();
        String suffix = "|" + teacher.getId();
        int count = 0;
        for (String key : busyTeacher) {
            if (key.endsWith(suffix)) count++;
        }
        // если период меньше недели, масштабируем норму пропорционально рабочим дням (6-дневная учебная неделя)
        double scale = Math.min(1.0, Math.max(0.2, days.size() / 6.0));
        int limit = Math.max(1, (int) Math.ceil(max * scale));
        return count >= limit;
    }

    private boolean violatesMaxLessonsPerDay(Task task, LocalDate day, Map<String, Object> constraints,
                                             boolean relaxSoft, Map<String, Integer> groupDayCount) {
        if (relaxSoft) return false;
        for (Map<String, Object> c : constraintList(constraints, "max_lessons_per_day")) {
            String group = str(c, "group");
            if (!group.isBlank() && !equalsName(group, task.group().getName())) continue;
            int max = intVal(c.get("max"), 99);
            int current = groupDayCount.getOrDefault(day + "|" + task.group().getId(), 0);
            if (current >= max) return true;
        }
        return false;
    }

    private boolean violatesSubjectTimePreference(Task task, TimeSlot slot, Map<String, Object> constraints, boolean relaxSoft) {
        if (relaxSoft) return false;
        for (Map<String, Object> c : constraintList(constraints, "subject_time_preference")) {
            String subject = str(c, "subject");
            if (!subject.isBlank() && !containsIgnoreCase(task.subject().getName(), subject)) continue;
            String type = str(c, "type");
            if (!type.isBlank() && !task.lessonType().name().equalsIgnoreCase(type)) continue;
            String pref = str(c, "timeOfDay").toUpperCase();
            int pair = slot.getPairNumber() == null ? 0 : slot.getPairNumber();
            if ("MORNING".equals(pref) && pair > 2) return true;
            if ("AFTERNOON".equals(pref) && pair <= 2) return true;
        }
        return false;
    }

    private boolean violatesAvoidTeacherOnDay(Teacher teacher, LocalDate day, Map<String, Object> constraints, boolean relaxSoft) {
        if (relaxSoft) return false;
        for (Map<String, Object> c : constraintList(constraints, "avoid_teacher_on_day")) {
            String name = str(c, "teacher");
            String targetDay = str(c, "day").toUpperCase();
            if (name.isBlank() || targetDay.isBlank()) continue;
            boolean teacherMatch = normalize(teacher.getLastName()).contains(normalize(name))
                    || normalize(teacher.getFirstName()).contains(normalize(name));
            if (teacherMatch && day.getDayOfWeek().name().equals(targetDay)) return true;
        }
        return false;
    }

    private boolean violatesRoomTypePreference(Task task, Room room, Map<String, Object> constraints, boolean relaxSoft) {
        if (relaxSoft) return false;
        for (Map<String, Object> c : constraintList(constraints, "room_type_preference")) {
            String subject = str(c, "subject");
            if (!subject.isBlank() && !containsIgnoreCase(task.subject().getName(), subject)) continue;
            String roomType = str(c, "roomType").toUpperCase();
            String r = ((room.getNumber() == null ? "" : room.getNumber()) + " " + (room.getBuilding() == null ? "" : room.getBuilding())).toLowerCase();
            if ("GYM".equals(roomType) && !(r.contains("спорт") || r.contains("зал"))) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> constraintList(Map<String, Object> constraints, String key) {
        Object v = constraints.get(key);
        if (!(v instanceof List<?> list)) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) out.add((Map<String, Object>) map);
        }
        return out;
    }

    private List<String> describeConstraints(Map<String, Object> constraints) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> c : constraintList(constraints, "avoid_teacher_on_day"))
            out.add("Не ставить " + str(c, "teacher") + " в " + str(c, "day"));
        for (Map<String, Object> c : constraintList(constraints, "subject_time_preference"))
            out.add(str(c, "subject") + " " + str(c, "type") + " " + str(c, "timeOfDay"));
        for (Map<String, Object> c : constraintList(constraints, "room_type_preference"))
            out.add(str(c, "subject") + " в " + str(c, "roomType"));
        for (Map<String, Object> c : constraintList(constraints, "max_lessons_per_day"))
            out.add("Макс. пар/день " + str(c, "group") + ": " + c.get("max"));
        return out;
    }

    private String str(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private int intVal(Object v, int def) {
        if (v instanceof Number n) return n.intValue();
        try { return v == null ? def : Integer.parseInt(String.valueOf(v)); } catch (Exception e) { return def; }
    }

    private boolean containsIgnoreCase(String text, String needle) {
        return normalize(text).contains(normalize(needle));
    }

    private boolean equalsName(String a, String b) {
        return normalize(a).equals(normalize(b));
    }

    private String normalize(String v) {
        return v == null ? "" : v.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
