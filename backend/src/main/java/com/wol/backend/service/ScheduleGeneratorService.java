package com.wol.backend.service;

import com.wol.backend.dto.GeneratorRequest;
import com.wol.backend.dto.GeneratorResult;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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

    private record Task(Group group, Subject subject, LessonType lessonType) {}

    private record Placement(LocalDate day, TimeSlot slot, Teacher teacher, Room room) {}

    private static final DateTimeFormatter VERSION_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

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

    public ScheduleGeneratorService(GroupRepository groupRepository,
                                    CurriculumRepository curriculumRepository,
                                    TeacherRepository teacherRepository,
                                    RoomRepository roomRepository,
                                    TimeSlotRepository timeSlotRepository,
                                    SubjectRepository subjectRepository,
                                    ScheduleEntryRepository scheduleEntryRepository,
                                    ScheduleVersionRepository scheduleVersionRepository,
                                    ReferenceScheduleService referenceScheduleService,
                                    TeacherSubjectRepository teacherSubjectRepository) {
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

        List<Group> groups = resolveGroups(faculties, groupFilter, studyForms, courses, levels);
        if (groups.isEmpty()) {
            throw new IllegalArgumentException("Не найдены группы для генерации");
        }

        boolean avoidTeacher = request.avoidTeacherConflicts();
        boolean avoidRoom = request.avoidRoomConflicts();
        boolean avoidGroup = request.avoidGroupConflicts();
        boolean respectRoomTypes = request.respectRoomTypes();
        boolean respectTeacherNorm = request.respectTeacherNorm();

        List<CurriculumEntry> curricula = buildCurricula(groups);
        List<Teacher> teachers = teacherRepository.findAll();
        List<Room> rooms = roomRepository.findAll();
        List<TimeSlot> slots = timeSlotRepository.findAllByOrderByPairNumberAsc();
        if (curricula.isEmpty() || teachers.isEmpty() || rooms.isEmpty() || slots.isEmpty()) {
            return new GeneratorResult(0, 0, 0, List.of("Недостаточно данных для генерации"), "Недостаточно данных");
        }

        ScheduleVersion version = new ScheduleVersion();
        version.setName("Версия " + (scheduleVersionRepository.count() + 1)
                + " от " + LocalDateTime.now().format(VERSION_TIME));
        version.setStatus(ScheduleStatus.DRAFT);
        version.setIsActive(false);
        version = scheduleVersionRepository.save(version);

        List<LocalDate> days = buildDays(startDate, endDate);
        Map<String, Object> constraints = request.constraints() == null ? Map.of() : request.constraints();
        List<String> appliedConstraints = describeConstraints(constraints);
        if (referenceScheduleService.hasReferenceData()) {
            appliedConstraints.add("Потоковые лекции по эталону");
            appliedConstraints.add("Пары преподавателя подряд");
            appliedConstraints.add("Спортзал для физической культуры");
        }
        List<String> unplacedConstraints = new ArrayList<>();

        Map<String, List<Teacher>> taskTeachers = buildTaskTeacherMap(curricula, teachers);
        List<Task> tasks = buildTasks(curricula, days.size());
        java.util.Random random = new java.util.Random(System.nanoTime());
        Map<Boolean, List<Task>> byType = new java.util.HashMap<>();
        for (Task task : tasks) byType.computeIfAbsent(task.lessonType() == LessonType.LECTURE, k -> new ArrayList<>()).add(task);
        List<Task> lectures = byType.getOrDefault(true, new ArrayList<>());
        List<Task> practices = byType.getOrDefault(false, new ArrayList<>());
        java.util.Collections.shuffle(lectures, random);
        java.util.Collections.shuffle(practices, random);
        if (referenceScheduleService.hasReferenceData()) {
            lectures.sort(Comparator.comparing((Task t) -> t.subject().getName()).thenComparing(t -> t.group().getName()));
            practices.sort(Comparator.comparing((Task t) -> t.subject().getName()).thenComparing(t -> t.group().getName()));
            java.util.Collections.shuffle(lectures.subList(0, lectures.size()), random);
            java.util.Collections.shuffle(practices.subList(0, practices.size()), random);
        }
        tasks = new ArrayList<>(lectures.size() + practices.size());
        tasks.addAll(lectures);
        tasks.addAll(practices);

        int maxPerGroup = Math.max(1, days.size() * slots.size());
        Map<UUID, Integer> plannedPerGroup = new HashMap<>();
        List<Task> limitedTasks = new ArrayList<>();
        List<String> overflow = new ArrayList<>();
        for (Task task : tasks) {
            int count = plannedPerGroup.getOrDefault(task.group().getId(), 0);
            if (count >= maxPerGroup) {
                overflow.add(task.subject().getName() + " (" + task.group().getName() + ", " + task.lessonType() + ")");
                continue;
            }
            plannedPerGroup.put(task.group().getId(), count + 1);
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
        Set<Task> placedTasks = new HashSet<>();

        for (Task task : tasks) {
            if (placedTasks.contains(task)) continue;

            Placement placement = tryPlaceTask(task, days, slots, taskTeachers, teachers, rooms,
                    avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, respectTeacherNorm, constraints, false,
                    busyTeacher, busyRoom, busyGroup, groupDayCount, teacherDaySlots, generated);
            if (placement == null) {
                placement = tryPlaceTask(task, days, slots, taskTeachers, teachers, rooms,
                        avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, respectTeacherNorm, constraints, true,
                        busyTeacher, busyRoom, busyGroup, groupDayCount, teacherDaySlots, generated);
                if (placement != null) {
                    unplacedConstraints.add(task.subject().getName() + " (" + task.group().getName() + "): мягкое ограничение ослаблено");
                }
            }
            if (placement == null) {
                unplaced.add(task.subject().getName() + " (" + task.group().getName() + ", " + task.lessonType() + ")");
                continue;
            }

            placedTasks.add(task);
            if (task.lessonType() == LessonType.LECTURE) {
                placeFlowMates(task, placement, tasks, placedTasks, busyGroup, groupDayCount,
                        teacherDaySlots, generated);
            }
        }

        for (ScheduleEntry entry : generated) {
            entry.setVersion(version);
        }
        scheduleEntryRepository.saveAll(generated);
        List<String> unplacedAll = new ArrayList<>(overflow);
        unplacedAll.addAll(unplaced);
        String message = "✅ Расписание сгенерировано в версии «" + version.getName() + "». Пар: " + generated.size()
                + ". Жестких конфликтов: 0. Учтено пожеланий: " + appliedConstraints.size() + ".";
        if (!unplacedConstraints.isEmpty()) {
            message += " Учтено не всех пожеланий: " + unplacedConstraints.size() + ".";
        }
        if (!overflow.isEmpty()) {
            message += " Часть пар не запланирована: превышена вместимость периода (дни×слоты).";
        }
        return new GeneratorResult(generated.size(), 0, unplacedAll.size(), unplacedAll, message,
                appliedConstraints, unplacedConstraints, version.getId(), version.getName());
    }

    private List<CurriculumEntry> buildCurricula(List<Group> groups) {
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
            Map<String, PlanHours> hoursBySubject = new LinkedHashMap<>();
            for (CurriculumPlanItem item : plan.getItems()) {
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

    private int value(Integer value) {
        return value == null ? 0 : Math.max(0, value);
    }

    private List<Task> buildTasks(List<CurriculumEntry> curricula, int workingDays) {
        List<Task> tasks = new ArrayList<>();
        int weeks = Math.max(1, (int) Math.ceil(workingDays / 6.0));
        for (CurriculumEntry c : curricula) {
            int lecturePairs = hoursToPairsForPeriod(c.getLectureHours(), weeks);
            int practicePairs = hoursToPairsForPeriod(c.getPracticeHours(), weeks);
            int totalPairs = hoursToPairsForPeriod(c.getTotalHours(), weeks);
            int remaining = Math.max(0, totalPairs - lecturePairs - practicePairs);
            for (int i = 0; i < lecturePairs; i++) tasks.add(new Task(c.getGroup(), c.getSubject(), LessonType.LECTURE));
            for (int i = 0; i < practicePairs; i++) tasks.add(new Task(c.getGroup(), c.getSubject(), LessonType.PRACTICE));
            for (int i = 0; i < remaining; i++) tasks.add(new Task(c.getGroup(), c.getSubject(), LessonType.PRACTICE));
        }
        return tasks;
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

    private List<Group> resolveGroups(List<String> faculties, String groupFilter, List<String> studyForms, List<Integer> courses, List<String> levels) {
        return groupRepository.findAll().stream()
                .filter(group -> faculties.isEmpty() || faculties.stream().anyMatch(v -> "ALL".equalsIgnoreCase(v) || equalsName(group.getFaculty(), v)))
                .filter(group -> studyForms.isEmpty() || studyForms.stream().anyMatch(v -> "ALL".equalsIgnoreCase(v) || equalsName(group.getStudyForm(), v)))
                .filter(group -> levels.isEmpty() || levels.stream().anyMatch(v -> "ALL".equalsIgnoreCase(v) || equalsName(group.getEducationLevel(), v)))
                .filter(group -> courses.isEmpty() || (group.getCourse() != null && courses.contains(group.getCourse())))
                .filter(group -> groupFilter.isBlank() || "ALL".equalsIgnoreCase(groupFilter)
                        || equalsName(group.getName(), groupFilter))
                .sorted(Comparator.comparing(Group::getName))
                .toList();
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

    private Placement tryPlaceTask(Task task, List<LocalDate> days, List<TimeSlot> slots,
                                   Map<String, List<Teacher>> taskTeachers, List<Teacher> allTeachers,
                                   List<Room> rooms, boolean avoidTeacher, boolean avoidRoom,
                                   boolean avoidGroup, boolean respectRoomTypes, boolean respectTeacherNorm,
                                   Map<String, Object> constraints,
                                   boolean relaxSoft, Set<String> busyTeacher, Set<String> busyRoom,
                                   Set<String> busyGroup, Map<String, Integer> groupDayCount,
                                   Map<String, Set<Integer>> teacherDaySlots, List<ScheduleEntry> generated) {
        java.util.Random random = new java.util.Random(System.nanoTime());
        List<Teacher> candidates = new ArrayList<>(taskTeachers.getOrDefault(
                taskTeacherKey(task.group().getId(), task.subject().getId()), allTeachers));
        java.util.Collections.shuffle(candidates, random);
        candidates.sort(Comparator.comparingInt((Teacher t) -> teacherLoad(t, busyTeacher)));
        List<Room> orderedRooms = orderRooms(task, rooms, random);
        List<LocalDate> shuffledDays = new ArrayList<>(days);
        java.util.Collections.shuffle(shuffledDays, random);
        List<LocalDate> orderedDays = orderDays(shuffledDays, task);
        for (LocalDate day : orderedDays) {
            if (violatesMaxLessonsPerDay(task, day, constraints, relaxSoft, groupDayCount)) continue;
            for (Teacher teacher : candidates) {
                if (violatesAvoidTeacherOnDay(teacher, day, constraints, relaxSoft)) continue;
                if (respectTeacherNorm && teacherWeeklyOverloaded(teacher, busyTeacher, days, 10)) continue;
                List<TimeSlot> shuffledSlots = new ArrayList<>(slots);
                java.util.Collections.shuffle(shuffledSlots, random);
                List<TimeSlot> orderedSlots = orderSlots(shuffledSlots, task, teacher, day, teacherDaySlots, relaxSoft);
                for (TimeSlot slot : orderedSlots) {
                    String slotKey = day + "|" + slot.getId();
                    if (avoidGroup && busyGroup.contains(slotKey + "|" + task.group().getId())) continue;
                    if (violatesSubjectTimePreference(task, slot, constraints, relaxSoft)) continue;
                    if (avoidTeacher && busyTeacher.contains(slotKey + "|" + teacher.getId())) continue;
                    for (Room room : orderedRooms) {
                        if (respectRoomTypes && !roomMatches(task.subject(), task.lessonType(), room)) continue;
                        if (violatesRoomTypePreference(task, room, constraints, relaxSoft)) continue;
                        if (avoidRoom && busyRoom.contains(slotKey + "|" + room.getId())) continue;

                        generated.add(createEntry(day, slot, task.group(), task.subject(), teacher, room, task.lessonType()));
                        busyGroup.add(slotKey + "|" + task.group().getId());
                        busyTeacher.add(slotKey + "|" + teacher.getId());
                        busyRoom.add(slotKey + "|" + room.getId());
                        groupDayCount.merge(day + "|" + task.group().getId(), 1, Integer::sum);
                        teacherDaySlots.computeIfAbsent(day + "|" + teacher.getId(), ignored -> new HashSet<>())
                                .add(slot.getPairNumber());
                        return new Placement(day, slot, teacher, room);
                    }
                }
            }
        }
        return null;
    }

    private void placeFlowMates(Task task, Placement placement, List<Task> tasks, Set<Task> placedTasks,
                                Set<String> busyGroup, Map<String, Integer> groupDayCount,
                                Map<String, Set<Integer>> teacherDaySlots, List<ScheduleEntry> generated) {
        Set<String> flowGroups = referenceScheduleService.flowGroupsForSubject(task.subject().getName());
        if (flowGroups.isEmpty()) return;
        String slotKey = placement.day() + "|" + placement.slot().getId();
        for (Task other : tasks) {
            if (other == task || placedTasks.contains(other)) continue;
            if (other.lessonType() != LessonType.LECTURE) continue;
            if (!equalsName(other.subject().getName(), task.subject().getName())) continue;
            if (!flowGroups.contains(other.group().getName())) continue;
            if (!equalsName(other.group().getFaculty(), task.group().getFaculty())) continue;
            if (busyGroup.contains(slotKey + "|" + other.group().getId())) continue;

            generated.add(createEntry(placement.day(), placement.slot(), other.group(), other.subject(),
                    placement.teacher(), placement.room(), other.lessonType()));
            busyGroup.add(slotKey + "|" + other.group().getId());
            groupDayCount.merge(placement.day() + "|" + other.group().getId(), 1, Integer::sum);
            placedTasks.add(other);
        }
        teacherDaySlots.computeIfAbsent(placement.day() + "|" + placement.teacher().getId(), ignored -> new HashSet<>())
                .add(placement.slot().getPairNumber());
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
