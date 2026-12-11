package com.wol.backend.service;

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
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ReferenceScheduleImporter {

    private static final Logger log = LoggerFactory.getLogger(ReferenceScheduleImporter.class);

    private static final Map<Integer, LocalTime[]> DEFAULT_SLOTS = Map.of(
            1, new LocalTime[]{LocalTime.of(8, 30), LocalTime.of(10, 0)},
            2, new LocalTime[]{LocalTime.of(10, 10), LocalTime.of(11, 40)},
            3, new LocalTime[]{LocalTime.of(12, 30), LocalTime.of(14, 0)},
            4, new LocalTime[]{LocalTime.of(14, 10), LocalTime.of(15, 40)},
            5, new LocalTime[]{LocalTime.of(16, 0), LocalTime.of(17, 30)},
            6, new LocalTime[]{LocalTime.of(17, 40), LocalTime.of(19, 10)}
    );

    public record ImportResult(int groups, int teachers, int subjects, int rooms,
                               int scheduleEntries, int curricula) {
        public static ImportResult empty() {
            return new ImportResult(0, 0, 0, 0, 0, 0);
        }

        public boolean importedAnything() {
            return groups + teachers + subjects + rooms + scheduleEntries + curricula > 0;
        }
    }

    private final ReferenceScheduleService referenceScheduleService;
    private final GroupRepository groupRepository;
    private final TeacherRepository teacherRepository;
    private final SubjectRepository subjectRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final CurriculumRepository curriculumRepository;

    public ReferenceScheduleImporter(ReferenceScheduleService referenceScheduleService,
                                     GroupRepository groupRepository,
                                     TeacherRepository teacherRepository,
                                     SubjectRepository subjectRepository,
                                     RoomRepository roomRepository,
                                     TimeSlotRepository timeSlotRepository,
                                     ScheduleEntryRepository scheduleEntryRepository,
                                     CurriculumRepository curriculumRepository) {
        this.referenceScheduleService = referenceScheduleService;
        this.groupRepository = groupRepository;
        this.teacherRepository = teacherRepository;
        this.subjectRepository = subjectRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.curriculumRepository = curriculumRepository;
    }

    @Transactional
    public ImportResult importIfNeeded() {
        List<ReferenceScheduleService.ReferenceRecord> records = referenceScheduleService.records();
        if (records.isEmpty()) {
            return ImportResult.empty();
        }

        int newGroups = 0;
        int newTeachers = 0;
        int newSubjects = 0;
        int newRooms = 0;

        Map<Integer, TimeSlot> slots = ensureTimeSlots(records);
        Map<String, Group> groups = new LinkedHashMap<>();
        Map<String, Teacher> teachers = new LinkedHashMap<>();
        Map<String, Subject> subjects = new LinkedHashMap<>();
        Map<String, Room> rooms = new LinkedHashMap<>();

        for (ReferenceScheduleService.ReferenceRecord record : records) {
            if (!groups.containsKey(record.group())) {
                groups.put(record.group(), ensureGroup(record.group()));
                newGroups++;
            }
            String teacherKey = ReferenceScheduleService.teacherKey(record.teacher());
            if (!teachers.containsKey(teacherKey)) {
                teachers.put(teacherKey, ensureTeacher(record.teacher()));
                newTeachers++;
            }
            String subjectKey = normalize(record.subject());
            if (!subjects.containsKey(subjectKey)) {
                subjects.put(subjectKey, ensureSubject(record.subject()));
                newSubjects++;
            }
            String roomKey = normalize(record.room());
            if (!rooms.containsKey(roomKey)) {
                rooms.put(roomKey, ensureRoom(record.room()));
                newRooms++;
            }
        }

        Map<String, PairCount> pairCounts = new LinkedHashMap<>();
        Map<String, Map<String, PairCount>> weeklyCounts = new HashMap<>();
        int importedEntries = 0;

        for (ReferenceScheduleService.ReferenceRecord record : records) {
            Group group = groups.get(record.group());
            Subject subject = subjects.get(normalize(record.subject()));
            Teacher teacher = teachers.get(ReferenceScheduleService.teacherKey(record.teacher()));
            Room room = rooms.get(normalize(record.room()));
            TimeSlot slot = slots.get(record.timeSlot());
            if (group == null || subject == null || teacher == null || room == null || slot == null) {
                continue;
            }

            String key = record.group() + "|" + normalize(record.subject());
            PairCount count = pairCounts.computeIfAbsent(key, ignored -> new PairCount());
            count.add(record.lessonType());
            LocalDate weekStart = record.date().with(DayOfWeek.MONDAY);
            weeklyCounts.computeIfAbsent(weekStart.toString(), ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(key, ignored -> new PairCount())
                    .add(record.lessonType());

            if (scheduleEntryRepository.existsByDateAndTimeSlotIdAndGroupIdAndSubjectIdAndTeacherId(
                    record.date(), slot.getId(), group.getId(), subject.getId(), teacher.getId())) {
                continue;
            }

            ScheduleEntry entry = new ScheduleEntry();
            entry.setDate(record.date());
            entry.setTimeSlot(slot);
            entry.setGroup(group);
            entry.setSubject(subject);
            entry.setTeacher(teacher);
            entry.setRoom(room);
            entry.setLessonType(record.lessonType());
            entry.setStatus(ScheduleStatus.PUBLISHED);
            scheduleEntryRepository.save(entry);
            importedEntries++;
        }

        int importedCurricula = importCurricula(groups, subjects, pairCounts, weeklyCounts);

        log.info("Reference schedule imported: groups={}, teachers={}, subjects={}, rooms={}, entries={}, curricula={}",
                newGroups, newTeachers, newSubjects, newRooms, importedEntries, importedCurricula);

        return new ImportResult(newGroups, newTeachers, newSubjects, newRooms, importedEntries, importedCurricula);
    }

    private Map<Integer, TimeSlot> ensureTimeSlots(List<ReferenceScheduleService.ReferenceRecord> records) {
        Set<Integer> required = new HashSet<>();
        for (ReferenceScheduleService.ReferenceRecord record : records) {
            required.add(record.timeSlot());
        }
        Map<Integer, TimeSlot> slots = new HashMap<>();
        for (Integer pair : required) {
            TimeSlot slot = timeSlotRepository.findByPairNumber(pair).orElseGet(() -> {
                LocalTime[] times = DEFAULT_SLOTS.getOrDefault(pair,
                        new LocalTime[]{LocalTime.of(8, 30), LocalTime.of(10, 0)});
                TimeSlot created = new TimeSlot();
                created.setPairNumber(pair);
                created.setStartTime(times[0]);
                created.setEndTime(times[1]);
                return timeSlotRepository.save(created);
            });
            slots.put(pair, slot);
        }
        return slots;
    }

    private Group ensureGroup(String name) {
        return groupRepository.findByName(name).orElseGet(() -> {
            Group group = new Group();
            group.setName(name);
            group.setFaculty(facultyFor(name));
            group.setCourse(courseFor(name));
            group.setStudyForm(studyFormFor(name));
            group.setEducationLevel(educationLevelFor(name));
            return groupRepository.save(group);
        });
    }

    private Teacher ensureTeacher(String displayName) {
        TeacherName parsed = parseTeacher(displayName);
        return teacherRepository
                .findFirstByLastNameAndFirstNameAndMiddleName(
                        parsed.lastName(), parsed.firstName(), parsed.middleName())
                .orElseGet(() -> {
                    Teacher teacher = new Teacher();
                    teacher.setLastName(parsed.lastName());
                    teacher.setFirstName(parsed.firstName());
                    teacher.setMiddleName(parsed.middleName());
                    teacher.setDepartment(departmentFor(parsed.lastName()));
                    return teacherRepository.save(teacher);
                });
    }

    private Subject ensureSubject(String name) {
        return subjectRepository.findByName(name).orElseGet(() -> {
            Subject subject = new Subject();
            subject.setName(name);
            return subjectRepository.save(subject);
        });
    }

    private Room ensureRoom(String number) {
        return roomRepository.findByNumber(number).orElseGet(() -> {
            Room room = new Room();
            room.setNumber(number);
            room.setBuilding(isGym(number) ? "Спортивный корпус" : "Главный корпус");
            room.setCapacity(isGym(number) ? 100 : 30);
            return roomRepository.save(room);
        });
    }

    private int importCurricula(Map<String, Group> groups,
                                Map<String, Subject> subjects,
                                Map<String, PairCount> pairCounts,
                                Map<String, Map<String, PairCount>> weeklyCounts) {
        int created = 0;
        for (Map.Entry<String, Group> groupEntry : groups.entrySet()) {
            for (Map.Entry<String, Subject> subjectEntry : subjects.entrySet()) {
                String key = groupEntry.getKey() + "|" + subjectEntry.getKey();
                PairCount total = pairCounts.get(key);
                if (total == null) continue;
                Group group = groupEntry.getValue();
                Subject subject = subjectEntry.getValue();
                if (curriculumRepository.findByGroupIdAndSubjectId(group.getId(), subject.getId()).isPresent()) {
                    continue;
                }

                int lecturePairs = 0;
                int practicePairs = 0;
                for (Map<String, PairCount> week : weeklyCounts.values()) {
                    PairCount count = week.get(key);
                    if (count == null) continue;
                    lecturePairs = Math.max(lecturePairs, count.lecture);
                    practicePairs = Math.max(practicePairs, count.practice + count.lab);
                }

                CurriculumEntry curriculum = new CurriculumEntry();
                curriculum.setGroup(group);
                curriculum.setSubject(subject);
                curriculum.setLectureHours(lecturePairs * 16);
                curriculum.setPracticeHours(practicePairs * 16);
                curriculum.setTotalHours((lecturePairs + practicePairs) * 16);
                curriculumRepository.save(curriculum);
                created++;
            }
        }
        return created;
    }

    private String facultyFor(String group) {
        String value = group == null ? "" : group.toUpperCase(Locale.ROOT);
        if (value.startsWith("ОЮБ")) return "Юридический факультет";
        if (value.startsWith("ОЭБ")) return "Экономический факультет";
        if (value.startsWith("ОБГ")) return "Факультет государственного управления";
        if (value.contains("Ю")) return "Юридический факультет";
        if (value.startsWith("ОГБ") || value.startsWith("ЗМ") || value.startsWith("ЗЭ")
                || value.startsWith("ОЭГ")) {
            return "Факультет государственного и муниципального управления и экономики";
        }
        return "Общий факультет";
    }

    private Integer courseFor(String group) {
        if (group == null) return 1;
        String[] parts = group.split("-");
        for (String part : parts) {
            if (part.length() >= 2 && Character.isDigit(part.charAt(0)) && Character.isDigit(part.charAt(1))) {
                return Math.max(1, Character.getNumericValue(part.charAt(0)));
            }
        }
        return 1;
    }

    private String studyFormFor(String group) {
        String value = group == null ? "" : group.toUpperCase(Locale.ROOT);
        if (value.startsWith("З")) return "Заочная";
        if (value.startsWith("ОЗ") || value.startsWith("В")) return "Очно-заочная";
        return "Очная";
    }

    private String educationLevelFor(String group) {
        String value = group == null ? "" : group.toLowerCase(Locale.ROOT);
        for (String part : value.split("-")) {
            String letters = part.replaceAll("[^a-zа-я]", "");
            if (letters.isEmpty()) continue;
            if (letters.endsWith("м")) return "MASTER";
            if (letters.endsWith("б")) return "BACHELOR";
            if (letters.endsWith("с")) return "SPECIALIST";
        }
        return "BACHELOR";
    }

    private boolean isGym(String room) {
        String value = room == null ? "" : room.toLowerCase(Locale.ROOT);
        return value.contains("спорт") || value.contains("зал");
    }

    private TeacherName parseTeacher(String displayName) {
        if (displayName == null || displayName.isBlank()
                || ReferenceScheduleService.DEFAULT_TEACHER.equals(displayName)) {
            return new TeacherName(ReferenceScheduleService.DEFAULT_TEACHER, "", "");
        }
        String[] tokens = displayName.trim().split("\\s+");
        String lastName = tokens[0];
        String firstName = "";
        String middleName = "";
        if (tokens.length > 1) {
            String initials = tokens[1].replace(".", "");
            if (!initials.isBlank()) {
                firstName = initials.substring(0, 1) + ".";
                if (initials.length() > 1) {
                    middleName = initials.substring(1, 2) + ".";
                }
            }
        }
        return new TeacherName(lastName, firstName, middleName);
    }

    private String departmentFor(String lastName) {
        String value = lastName == null ? "" : lastName.toLowerCase(Locale.ROOT);
        if (value.contains("жилина") || value.contains("борисова")) return "Кафедра экономики";
        if (value.contains("воронцова") || value.contains("ибрагимова") || value.contains("рахимова")) {
            return "Кафедра права";
        }
        return "Кафедра государственного управления";
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record TeacherName(String lastName, String firstName, String middleName) {
    }

    private static final class PairCount {
        private int lecture;
        private int practice;
        private int lab;

        private void add(LessonType type) {
            if (type == LessonType.LECTURE) lecture++;
            else if (type == LessonType.LAB) lab++;
            else practice++;
        }
    }
}
