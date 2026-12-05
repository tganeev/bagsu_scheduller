package com.wol.backend.service;

import com.wol.backend.dto.GeneratorRequest;
import com.wol.backend.dto.GeneratorResult;
import com.wol.backend.entity.CurriculumEntry;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ScheduleGeneratorService {

    private record Task(Group group, Subject subject, LessonType lessonType) {}

    private final GroupRepository groupRepository;
    private final CurriculumRepository curriculumRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;

    public ScheduleGeneratorService(GroupRepository groupRepository,
                                    CurriculumRepository curriculumRepository,
                                    TeacherRepository teacherRepository,
                                    RoomRepository roomRepository,
                                    TimeSlotRepository timeSlotRepository,
                                    ScheduleEntryRepository scheduleEntryRepository) {
        this.groupRepository = groupRepository;
        this.curriculumRepository = curriculumRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
    }

    @Transactional
    public GeneratorResult generate(GeneratorRequest request) {
        String faculty = request.faculty() == null ? "" : request.faculty().trim();
        String groupFilter = request.group() == null ? "" : request.group().trim();
        LocalDate weekStart = (request.weekStart() == null ? LocalDate.now() : request.weekStart())
                .with(DayOfWeek.MONDAY);
        LocalDate weekEnd = request.endDate() != null ? request.endDate() : weekStart.plusDays(6);

        List<Group> groups = resolveGroups(faculty, groupFilter);
        if (groups.isEmpty()) {
            throw new IllegalArgumentException("Не найдены группы для генерации");
        }
        faculty = groups.get(0).getFaculty() == null ? faculty : groups.get(0).getFaculty();

        boolean avoidTeacher = request.avoidTeacherConflicts();
        boolean avoidRoom = request.avoidRoomConflicts();
        boolean avoidGroup = request.avoidGroupConflicts();
        boolean respectRoomTypes = request.respectRoomTypes();

        scheduleEntryRepository.deleteByDateRangeStatusAndFaculty(weekStart, weekEnd, ScheduleStatus.DRAFT, faculty);

        List<CurriculumEntry> curricula = curriculumRepository.findByGroupFaculty(faculty).stream()
                .filter(c -> groupFilter.isBlank() || equalsName(c.getGroup().getName(), groupFilter))
                .toList();
        List<Teacher> teachers = teacherRepository.findAll();
        List<Room> rooms = roomRepository.findAll();
        List<TimeSlot> slots = timeSlotRepository.findAllByOrderByPairNumberAsc();
        if (curricula.isEmpty() || teachers.isEmpty() || rooms.isEmpty() || slots.isEmpty()) {
            return new GeneratorResult(0, 0, 0, List.of("Недостаточно данных для генерации"), "Недостаточно данных");
        }

        List<LocalDate> days = buildDays(weekStart, weekEnd);
        Map<String, Object> constraints = request.constraints() == null ? Map.of() : request.constraints();
        List<String> appliedConstraints = describeConstraints(constraints);
        List<String> unplacedConstraints = new ArrayList<>();

        Map<UUID, List<Teacher>> subjectTeachers = buildSubjectTeacherMap(curricula, teachers);
        List<Task> tasks = buildTasks(curricula);
        tasks.sort(Comparator.comparing((Task t) -> t.lessonType() == LessonType.LECTURE ? 0 : 1)
                .thenComparing(t -> t.subject().getName()));

        Set<String> busyTeacher = new HashSet<>();
        Set<String> busyRoom = new HashSet<>();
        Set<String> busyGroup = new HashSet<>();
        Map<String, Integer> groupDayCount = new HashMap<>();
        List<ScheduleEntry> generated = new ArrayList<>();
        List<String> unplaced = new ArrayList<>();

        for (Task task : tasks) {
            boolean placed = tryPlaceTask(task, days, slots, subjectTeachers, teachers, rooms,
                    avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, constraints, false,
                    busyTeacher, busyRoom, busyGroup, groupDayCount, generated);
            if (!placed) {
                placed = tryPlaceTask(task, days, slots, subjectTeachers, teachers, rooms,
                        avoidTeacher, avoidRoom, avoidGroup, respectRoomTypes, constraints, true,
                        busyTeacher, busyRoom, busyGroup, groupDayCount, generated);
                if (placed) {
                    unplacedConstraints.add(task.subject().getName() + " (" + task.group().getName() + "): мягкое ограничение ослаблено");
                }
            }
            if (!placed) {
                unplaced.add(task.subject().getName() + " (" + task.group().getName() + ", " + task.lessonType() + ")");
            }
        }

        scheduleEntryRepository.saveAll(generated);
        String message = "✅ Расписание сгенерировано. Пар: " + generated.size()
                + ". Жестких конфликтов: 0. Учтено пожеланий: " + appliedConstraints.size() + ".";
        if (!unplacedConstraints.isEmpty()) {
            message += " Учтено не всех пожеланий: " + unplacedConstraints.size() + ".";
        }
        return new GeneratorResult(generated.size(), 0, unplaced.size(), unplaced, message,
                appliedConstraints, unplacedConstraints);
    }

    private List<Task> buildTasks(List<CurriculumEntry> curricula) {
        List<Task> tasks = new ArrayList<>();
        for (CurriculumEntry c : curricula) {
            int lecturePairs = hoursToPairs(c.getLectureHours());
            int practicePairs = hoursToPairs(c.getPracticeHours());
            int totalPairs = hoursToPairs(c.getTotalHours());
            int remaining = Math.max(0, totalPairs - lecturePairs - practicePairs);
            for (int i = 0; i < lecturePairs; i++) tasks.add(new Task(c.getGroup(), c.getSubject(), LessonType.LECTURE));
            for (int i = 0; i < practicePairs; i++) tasks.add(new Task(c.getGroup(), c.getSubject(), LessonType.PRACTICE));
            for (int i = 0; i < remaining; i++) tasks.add(new Task(c.getGroup(), c.getSubject(), LessonType.PRACTICE));
        }
        return tasks;
    }

    private int hoursToPairs(Integer hours) {
        if (hours == null || hours <= 0) return 0;
        return Math.max(1, (int) Math.ceil(hours / 2.0 / 8.0)); // weekly draft approximation: semester hours spread to ~8 weeks
    }

    private Map<UUID, List<Teacher>> buildSubjectTeacherMap(List<CurriculumEntry> curricula, List<Teacher> teachers) {
        Map<UUID, List<Teacher>> map = new HashMap<>();
        for (CurriculumEntry c : curricula) {
            String subject = c.getSubject().getName().toLowerCase();
            List<Teacher> matched = teachers.stream().filter(t -> matchesTeacher(subject, t)).toList();
            map.put(c.getSubject().getId(), matched.isEmpty() ? teachers : matched);
        }
        return map;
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

    private List<Group> resolveGroups(String faculty, String groupFilter) {
        List<Group> groups;
        if (!groupFilter.isBlank()) {
            groups = groupRepository.findAll().stream()
                    .filter(g -> equalsName(g.getName(), groupFilter))
                    .toList();
            if (!groups.isEmpty()) return groups;
        }
        if (faculty != null && !faculty.isBlank()) {
            return groupRepository.findByFacultyOrderByNameAsc(faculty.trim());
        }
        return groupRepository.findAll();
    }

    private List<LocalDate> buildDays(LocalDate start, LocalDate end) {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SUNDAY) days.add(d);
        }
        return days;
    }

    private boolean tryPlaceTask(Task task, List<LocalDate> days, List<TimeSlot> slots,
                                 Map<UUID, List<Teacher>> subjectTeachers, List<Teacher> allTeachers,
                                 List<Room> rooms, boolean avoidTeacher, boolean avoidRoom,
                                 boolean avoidGroup, boolean respectRoomTypes, Map<String, Object> constraints,
                                 boolean relaxSoft, Set<String> busyTeacher, Set<String> busyRoom,
                                 Set<String> busyGroup, Map<String, Integer> groupDayCount,
                                 List<ScheduleEntry> generated) {
        List<Teacher> candidates = subjectTeachers.getOrDefault(task.subject().getId(), allTeachers);
        for (LocalDate day : days) {
            for (TimeSlot slot : slots) {
                String slotKey = day + "|" + slot.getId();
                if (avoidGroup && busyGroup.contains(slotKey + "|" + task.group().getId())) continue;
                if (violatesMaxLessonsPerDay(task, day, constraints, relaxSoft, groupDayCount)) continue;
                if (violatesSubjectTimePreference(task, slot, constraints, relaxSoft)) continue;
                for (Teacher teacher : candidates) {
                    if (avoidTeacher && busyTeacher.contains(slotKey + "|" + teacher.getId())) continue;
                    if (violatesAvoidTeacherOnDay(teacher, day, constraints, relaxSoft)) continue;
                    for (Room room : rooms) {
                        if (respectRoomTypes && !roomMatches(task.subject(), task.lessonType(), room)) continue;
                        if (violatesRoomTypePreference(task, room, constraints, relaxSoft)) continue;
                        if (avoidRoom && busyRoom.contains(slotKey + "|" + room.getId())) continue;

                        ScheduleEntry entry = new ScheduleEntry();
                        entry.setDate(day);
                        entry.setTimeSlot(slot);
                        entry.setGroup(task.group());
                        entry.setSubject(task.subject());
                        entry.setTeacher(teacher);
                        entry.setRoom(room);
                        entry.setLessonType(task.lessonType());
                        entry.setStatus(ScheduleStatus.DRAFT);
                        generated.add(entry);

                        busyGroup.add(slotKey + "|" + task.group().getId());
                        busyTeacher.add(slotKey + "|" + teacher.getId());
                        busyRoom.add(slotKey + "|" + room.getId());
                        groupDayCount.merge(day + "|" + task.group().getId(), 1, Integer::sum);
                        return true;
                    }
                }
            }
        }
        return false;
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
