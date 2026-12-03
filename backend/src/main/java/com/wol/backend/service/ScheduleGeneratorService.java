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
        if (faculty.isBlank()) {
            throw new IllegalArgumentException("Выберите поток/факультет");
        }
        LocalDate weekStart = (request.weekStart() == null ? LocalDate.now() : request.weekStart())
                .with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(5);

        boolean avoidTeacher = request.avoidTeacherConflicts();
        boolean avoidRoom = request.avoidRoomConflicts();
        boolean avoidGroup = request.avoidGroupConflicts();
        boolean respectRoomTypes = request.respectRoomTypes();

        scheduleEntryRepository.deleteByDateRangeStatusAndFaculty(weekStart, weekEnd, ScheduleStatus.DRAFT, faculty);

        List<Group> groups = groupRepository.findByFacultyOrderByNameAsc(faculty);
        List<CurriculumEntry> curricula = curriculumRepository.findByGroupFaculty(faculty);
        List<Teacher> teachers = teacherRepository.findAll();
        List<Room> rooms = roomRepository.findAll();
        List<TimeSlot> slots = timeSlotRepository.findAllByOrderByPairNumberAsc();
        if (groups.isEmpty() || curricula.isEmpty() || teachers.isEmpty() || rooms.isEmpty() || slots.isEmpty()) {
            return new GeneratorResult(0, 0, 0, List.of("Недостаточно данных для генерации"), "Недостаточно данных");
        }

        List<LocalDate> days = List.of(
                weekStart,
                weekStart.plusDays(1),
                weekStart.plusDays(2),
                weekStart.plusDays(3),
                weekStart.plusDays(4),
                weekStart.plusDays(5)
        );

        Map<UUID, List<Teacher>> subjectTeachers = buildSubjectTeacherMap(curricula, teachers);
        List<Task> tasks = buildTasks(curricula);
        tasks.sort(Comparator.comparing((Task t) -> t.lessonType() == LessonType.LECTURE ? 0 : 1)
                .thenComparing(t -> t.subject().getName()));

        Set<String> busyTeacher = new HashSet<>();
        Set<String> busyRoom = new HashSet<>();
        Set<String> busyGroup = new HashSet<>();
        List<ScheduleEntry> generated = new ArrayList<>();
        List<String> unplaced = new ArrayList<>();

        for (Task task : tasks) {
            boolean placed = false;
            List<Teacher> candidates = subjectTeachers.getOrDefault(task.subject().getId(), teachers);
            for (LocalDate day : days) {
                for (TimeSlot slot : slots) {
                    String slotKey = day + "|" + slot.getId();
                    if (avoidGroup && busyGroup.contains(slotKey + "|" + task.group().getId())) continue;
                    for (Teacher teacher : candidates) {
                        if (avoidTeacher && busyTeacher.contains(slotKey + "|" + teacher.getId())) continue;
                        for (Room room : rooms) {
                            if (respectRoomTypes && !roomMatches(task.subject(), task.lessonType(), room)) continue;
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
                            placed = true;
                            break;
                        }
                        if (placed) break;
                    }
                    if (placed) break;
                }
                if (placed) break;
            }
            if (!placed) {
                unplaced.add(task.subject().getName() + " (" + task.group().getName() + ", " + task.lessonType() + ")");
            }
        }

        scheduleEntryRepository.saveAll(generated);
        return new GeneratorResult(generated.size(), 0, unplaced.size(), unplaced,
                "Сгенерировано пар: " + generated.size());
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
}
