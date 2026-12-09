package com.wol.backend.config;

import com.wol.backend.entity.CurriculumEntry;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.entity.User;
import com.wol.backend.entity.UserRole;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TimeSlotRepository;
import com.wol.backend.repository.UserRepository;
import com.wol.backend.service.ReferenceScheduleImporter;
import com.wol.backend.service.ReferenceScheduleService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Component
@Order(1)
public class DataSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final GroupRepository groupRepository;
    private final SubjectRepository subjectRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final CurriculumRepository curriculumRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final ReferenceScheduleImporter referenceScheduleImporter;
    private final ReferenceScheduleService referenceScheduleService;

    public DataSeeder(UserRepository userRepository,
                      TeacherRepository teacherRepository,
                      GroupRepository groupRepository,
                      SubjectRepository subjectRepository,
                      RoomRepository roomRepository,
                      TimeSlotRepository timeSlotRepository,
                      ScheduleEntryRepository scheduleEntryRepository,
                      CurriculumRepository curriculumRepository,
                      PasswordEncoder passwordEncoder,
                      JdbcTemplate jdbcTemplate,
                      ReferenceScheduleImporter referenceScheduleImporter,
                      ReferenceScheduleService referenceScheduleService) {
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.groupRepository = groupRepository;
        this.subjectRepository = subjectRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.curriculumRepository = curriculumRepository;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
        this.referenceScheduleImporter = referenceScheduleImporter;
        this.referenceScheduleService = referenceScheduleService;
    }

    @Override
    public void run(ApplicationArguments args) {
        dropLegacyRoleConstraint();
        seedAdmin();
        if (referenceScheduleService.hasReferenceData()) {
            referenceScheduleImporter.importIfNeeded();
            backfillDirectoryFields();
            return;
        }
        seedDirectories();
        seedCurriculum();
        seedSchedule();
    }

    public synchronized void generateMockData() {
        dropLegacyRoleConstraint();
        seedAdmin();
        seedDirectories();
        seedCurriculum();
        seedSchedule();
    }

    private void dropLegacyRoleConstraint() {
        try {
            jdbcTemplate.execute("ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check");
        } catch (RuntimeException ignored) {
        }
        try {
            jdbcTemplate.execute("UPDATE student_groups SET education_level = 'BACHELOR' WHERE education_level IS NULL");
        } catch (RuntimeException ignored) {
        }
    }

    private void seedAdmin() {
        if (userRepository.findByEmail("admin").isPresent()) {
            return;
        }
        User admin = new User();
        admin.setEmail("admin");
        admin.setName("Administrator");
        admin.setPassword(passwordEncoder.encode("admin"));
        admin.setRole(UserRole.ADMIN);
        admin.setTimezone("UTC");
        userRepository.save(admin);
    }

    private void seedDirectories() {
        if (teacherRepository.count() == 0) {
            teacherRepository.saveAll(List.of(
                    teacher("Кондратьев", "Дмитрий", "Владимирович", "Кафедра математики"),
                    teacher("Исхакова", "Гульнара", "Равилевна", "Кафедра истории"),
                    teacher("Жилина", "Елена", "Владимировна", "Кафедра экономики"),
                    teacher("Кривошина", "Мария", "Андреевна", "Кафедра иностранных языков")
            ));
        }

        if (groupRepository.count() == 0) {
            groupRepository.saveAll(List.of(
                    group("ОБ-11-3", "Юридический факультет", 1),
                    group("ОЭБ-11-1", "Экономический факультет", 1),
                    group("ОЮБ-11-1", "Юридический факультет", 1),
                    group("ОЮБ-11-2", "Юридический факультет", 1)
            ));
        }

        if (subjectRepository.count() == 0) {
            subjectRepository.saveAll(List.of(
                    subject("Математика"),
                    subject("История России"),
                    subject("Экономическая теория"),
                    subject("Иностранный язык"),
                    subject("Теория государства и права")
            ));
        }

        if (roomRepository.count() == 0) {
            roomRepository.saveAll(List.of(
                    room("415"),
                    room("209"),
                    room("406"),
                    room("404"),
                    room("201Ц")
            ));
        }

        if (timeSlotRepository.count() == 0) {
            timeSlotRepository.saveAll(List.of(
                    timeSlot(1, LocalTime.of(8, 30), LocalTime.of(10, 0)),
                    timeSlot(2, LocalTime.of(10, 10), LocalTime.of(11, 40)),
                    timeSlot(3, LocalTime.of(12, 30), LocalTime.of(14, 0)),
                    timeSlot(4, LocalTime.of(14, 10), LocalTime.of(15, 40))
            ));
        }

        if (subjectRepository.findByName("Физическая культура").isEmpty()) {
            subjectRepository.save(subject("Физическая культура"));
        }
        if (teacherRepository.findByLastNameAndFirstName("Сидоров", "Алексей").isEmpty()) {
            teacherRepository.save(teacher("Сидоров", "Алексей", "Петрович", "Кафедра физической культуры"));
        }
        backfillDirectoryFields();
    }

    private void backfillDirectoryFields() {
        List<Group> groups = groupRepository.findAll();
        for (Group group : groups) {
            if (group.getStudyForm() == null || group.getStudyForm().isBlank()) {
                group.setStudyForm("Очная");
            }
        }
        groupRepository.saveAll(groups);

        List<Room> rooms = roomRepository.findAll();
        for (Room room : rooms) {
            if (room.getBuilding() == null || room.getBuilding().isBlank()) {
                room.setBuilding("Главный корпус");
            }
            if (room.getCapacity() == null) {
                room.setCapacity(30);
            }
        }
        roomRepository.saveAll(rooms);
    }

    private void seedCurriculum() {
        if (curriculumRepository.count() > 0) {
            return;
        }

        Group group = groupRepository.findByName("ОБ-11-3").orElse(null);
        if (group == null) {
            return;
        }

        addCurriculum(group, "Математика", 72, 36, 36);
        addCurriculum(group, "История России", 36, 18, 18);
        addCurriculum(group, "Экономическая теория", 72, 36, 36);
        addCurriculum(group, "Физическая культура", 36, 0, 36);
    }

    private void addCurriculum(Group group, String subjectName, int total, int lecture, int practice) {
        subjectRepository.findByName(subjectName).ifPresent(subject -> {
            CurriculumEntry entry = new CurriculumEntry();
            entry.setGroup(group);
            entry.setSubject(subject);
            entry.setTotalHours(total);
            entry.setLectureHours(lecture);
            entry.setPracticeHours(practice);
            curriculumRepository.save(entry);
        });
    }

    private void seedSchedule() {
        Group group = groupRepository.findByName("ОБ-11-3").orElse(null);
        Subject math = subjectRepository.findByName("Математика").orElse(null);
        Subject history = subjectRepository.findByName("История России").orElse(null);
        Subject economics = subjectRepository.findByName("Экономическая теория").orElse(null);
        Subject english = subjectRepository.findByName("Иностранный язык").orElse(null);
        Teacher kondratev = teacherRepository.findByLastNameAndFirstName("Кондратьев", "Дмитрий").orElse(null);
        Teacher iskhakova = teacherRepository.findByLastNameAndFirstName("Исхакова", "Гульнара").orElse(null);
        Teacher zhilina = teacherRepository.findByLastNameAndFirstName("Жилина", "Елена").orElse(null);
        Teacher krivoshina = teacherRepository.findByLastNameAndFirstName("Кривошина", "Мария").orElse(null);
        Room room415 = roomRepository.findByNumber("415").orElse(null);
        Room room209 = roomRepository.findByNumber("209").orElse(null);
        Room room406 = roomRepository.findByNumber("406").orElse(null);
        Room room404 = roomRepository.findByNumber("404").orElse(null);
        TimeSlot first = timeSlotRepository.findByPairNumber(1).orElse(null);
        TimeSlot second = timeSlotRepository.findByPairNumber(2).orElse(null);
        TimeSlot third = timeSlotRepository.findByPairNumber(3).orElse(null);

        LocalDate monday = LocalDate.now().with(DayOfWeek.MONDAY);

        if (scheduleEntryRepository.count() == 0 && group != null && first != null && second != null && third != null) {
            List<ScheduleEntry> entries = java.util.stream.Stream.of(
                    entry(monday, first, group, math, kondratev, room415, LessonType.PRACTICE),
                    entry(monday, second, group, history, iskhakova, room209, LessonType.LECTURE),
                    entry(monday.plusDays(1), second, group, economics, zhilina, room406, LessonType.LECTURE),
                    entry(monday.plusDays(2), third, group, english, krivoshina, room404, LessonType.PRACTICE)
            ).filter(java.util.Objects::nonNull).toList();

            scheduleEntryRepository.saveAll(entries);
        }

        ensureExtraSchedule(monday, group, economics, history, iskhakova, zhilina, room406, room209, first, second, third);
    }

    private void ensureExtraSchedule(LocalDate monday, Group group, Subject economics, Subject history,
                                     Teacher iskhakova, Teacher zhilina, Room room406, Room room209,
                                     TimeSlot first, TimeSlot second, TimeSlot third) {
        if (group == null || first == null || second == null || third == null) {
            return;
        }

        LocalDate saturday = monday.plusDays(5);
        if (!scheduleEntryRepository.existsByDateBetweenAndLessonType(monday, saturday, LessonType.LAB)) {
            ScheduleEntry lab = entry(monday.plusDays(4), first, group, economics, zhilina, room406, LessonType.LAB);
            if (lab != null) {
                scheduleEntryRepository.save(lab);
            }
        }

        Group secondGroup = groupRepository.findByName("ОЮБ-11-1").orElse(null);
        if (secondGroup != null && !scheduleEntryRepository.existsByDateBetweenAndGroupId(monday, saturday, secondGroup.getId())) {
            List<ScheduleEntry> entries = java.util.stream.Stream.of(
                    entry(monday.plusDays(1), third, secondGroup, history, iskhakova, room209, LessonType.LECTURE),
                    entry(monday.plusDays(2), first, secondGroup, economics, zhilina, room406, LessonType.PRACTICE)
            ).filter(java.util.Objects::nonNull).toList();
            scheduleEntryRepository.saveAll(entries);
        }
    }

    private Teacher teacher(String lastName, String firstName, String middleName, String department) {
        Teacher teacher = new Teacher();
        teacher.setLastName(lastName);
        teacher.setFirstName(firstName);
        teacher.setMiddleName(middleName);
        teacher.setDepartment(department);
        return teacher;
    }

    private Group group(String name, String faculty, Integer course) {
        Group group = new Group();
        group.setName(name);
        group.setFaculty(faculty);
        group.setCourse(course);
        group.setStudyForm("Очная");
        group.setEducationLevel("BACHELOR");
        return group;
    }

    private Subject subject(String name) {
        Subject subject = new Subject();
        subject.setName(name);
        return subject;
    }

    private Room room(String number) {
        Room room = new Room();
        room.setNumber(number);
        return room;
    }

    private TimeSlot timeSlot(int pairNumber, LocalTime start, LocalTime end) {
        TimeSlot slot = new TimeSlot();
        slot.setPairNumber(pairNumber);
        slot.setStartTime(start);
        slot.setEndTime(end);
        return slot;
    }

    private ScheduleEntry entry(LocalDate date, TimeSlot timeSlot, Group group, Subject subject,
                                Teacher teacher, Room room, LessonType lessonType) {
        if (subject == null || teacher == null || room == null) {
            return null;
        }
        ScheduleEntry entry = new ScheduleEntry();
        entry.setDate(date);
        entry.setTimeSlot(timeSlot);
        entry.setGroup(group);
        entry.setSubject(subject);
        entry.setTeacher(teacher);
        entry.setRoom(room);
        entry.setLessonType(lessonType);
        entry.setStatus(ScheduleStatus.PUBLISHED);
        return entry;
    }
}
