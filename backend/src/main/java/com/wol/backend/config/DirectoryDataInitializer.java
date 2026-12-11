package com.wol.backend.config;

import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
@Order(2)
public class DirectoryDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DirectoryDataInitializer.class);

    private static final String GMU_ECON_FACULTY = "Факультет государственного и муниципального управления и экономики";
    private static final String LAW_FACULTY = "Юридический факультет";

    private static final List<String> GROUP_NAMES = List.of(
            "ЗМм-21-1", "ЗЭм-21-2", "ЗЮб-31-1", "ЗЮб-31-2", "ЗЮб-32-2",
            "ЗЮм-11-1", "ЗЮм-11-2", "ОГБ-11-3", "ОГБ-21-3", "ОГБ-31-3",
            "ОГБ-41-3", "ОГБ-42-3", "ОЭГб-31-3", "ОЭГб-32-3", "ОЭБ-11-1",
            "ОЭБ-41-1", "ОЮБ-11-1", "ОЮБ-11-2", "ОЮБ-21-1", "ОЮБ-21-2",
            "ОЮБ-31-1", "ОЮБ-31-2", "ОЮБ-41-1", "ОЮБ-41-2", "ОЮм-11-2",
            "ОЮм-21-1"
    );

    private static final Map<Integer, LocalTime[]> TIME_SLOTS = new LinkedHashMap<>();

    static {
        TIME_SLOTS.put(1, new LocalTime[]{LocalTime.of(8, 30), LocalTime.of(10, 0)});
        TIME_SLOTS.put(2, new LocalTime[]{LocalTime.of(10, 10), LocalTime.of(11, 40)});
        TIME_SLOTS.put(3, new LocalTime[]{LocalTime.of(12, 30), LocalTime.of(14, 0)});
        TIME_SLOTS.put(4, new LocalTime[]{LocalTime.of(14, 10), LocalTime.of(15, 40)});
        TIME_SLOTS.put(5, new LocalTime[]{LocalTime.of(16, 0), LocalTime.of(17, 30)});
        TIME_SLOTS.put(6, new LocalTime[]{LocalTime.of(17, 40), LocalTime.of(19, 10)});
        TIME_SLOTS.put(7, new LocalTime[]{LocalTime.of(19, 20), LocalTime.of(20, 50)});
    }

    private static final List<RoomSpec> ROOMS = List.of(
            new RoomSpec("102Ц", "Главный корпус", 40),
            new RoomSpec("201Ц", "Главный корпус", 35),
            new RoomSpec("205", "Главный корпус", 30),
            new RoomSpec("206", "Главный корпус", 30),
            new RoomSpec("209", "Главный корпус", 45),
            new RoomSpec("301Ц", "Главный корпус", 50),
            new RoomSpec("304", "Главный корпус", 30),
            new RoomSpec("309Ц", "Главный корпус", 40),
            new RoomSpec("310", "Главный корпус", 35),
            new RoomSpec("310Ц", "Главный корпус", 45),
            new RoomSpec("315", "Главный корпус", 30),
            new RoomSpec("401Ц", "Главный корпус", 60),
            new RoomSpec("404", "Главный корпус", 35),
            new RoomSpec("406", "Главный корпус", 40),
            new RoomSpec("407", "Главный корпус", 30),
            new RoomSpec("409Ц", "Главный корпус", 50),
            new RoomSpec("413", "Главный корпус", 35),
            new RoomSpec("415", "Главный корпус", 45),
            new RoomSpec("420", "Главный корпус", 60),
            new RoomSpec("502Ц", "Главный корпус", 80),
            new RoomSpec("503Ц", "Главный корпус", 80),
            new RoomSpec("Спортзал", "Спортивный корпус", 100)
    );

    private final GroupRepository groupRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final CurriculumPlanRepository planRepository;

    public DirectoryDataInitializer(GroupRepository groupRepository,
                                    TeacherRepository teacherRepository,
                                    RoomRepository roomRepository,
                                    TimeSlotRepository timeSlotRepository,
                                    CurriculumPlanRepository planRepository) {
        this.groupRepository = groupRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.planRepository = planRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int groups = seedGroups();
        int teachers = seedTeachers();
        int rooms = seedRooms();
        int slots = seedTimeSlots();
        if (groups + teachers + rooms + slots > 0) {
            log.info("Directory init: groups={}, teachers={}, rooms={}, timeSlots={}", groups, teachers, rooms, slots);
        }
    }

    private int seedGroups() {
        if (groupRepository.count() > 0) {
            return 0;
        }
        List<CurriculumPlan> plans = planRepository.findAll();
        List<Group> created = new ArrayList<>();
        for (String name : GROUP_NAMES) {
            Group group = new Group();
            group.setName(name);
            group.setFaculty(facultyFor(name));
            group.setCourse(courseFor(name));
            group.setStudyForm(studyFormFor(name));
            group.setEducationLevel(educationLevelFor(name));
            resolvePlan(plans, group).ifPresent(group::setCurriculumPlan);
            created.add(group);
        }
        groupRepository.saveAll(created);
        return created.size();
    }

    private int seedTeachers() {
        if (teacherRepository.count() > 0) {
            return 0;
        }
        List<Teacher> teachers = readTeachers();
        teacherRepository.saveAll(teachers);
        return teachers.size();
    }

    private List<Teacher> readTeachers() {
        List<Teacher> teachers = new ArrayList<>();
        ClassPathResource resource = new ClassPathResource("teachers.txt");
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String value = line.trim();
                if (value.isEmpty() || value.startsWith("#")) {
                    continue;
                }
                String[] parts = value.split("[;\\t]");
                TeacherName parsed = parseTeacher(parts[0]);
                if (parsed.lastName().isBlank()) {
                    continue;
                }
                Teacher teacher = new Teacher();
                teacher.setLastName(parsed.lastName());
                teacher.setFirstName(parsed.firstName());
                teacher.setMiddleName(parsed.middleName());
                teacher.setDepartment(parts.length > 1 && !parts[1].isBlank()
                        ? parts[1].trim() : "Кафедра государственного управления");
                teachers.add(teacher);
            }
        } catch (IOException e) {
            log.warn("Could not read teachers.txt: {}", e.getMessage());
        }
        return teachers;
    }

    private int seedRooms() {
        if (roomRepository.count() > 0) {
            return 0;
        }
        List<Room> rooms = ROOMS.stream().map(spec -> {
            Room room = new Room();
            room.setNumber(spec.number());
            room.setBuilding(spec.building());
            room.setCapacity(spec.capacity());
            return room;
        }).toList();
        roomRepository.saveAll(rooms);
        return rooms.size();
    }

    private int seedTimeSlots() {
        if (timeSlotRepository.count() > 0) {
            return 0;
        }
        List<TimeSlot> slots = TIME_SLOTS.entrySet().stream().map(entry -> {
            TimeSlot slot = new TimeSlot();
            slot.setPairNumber(entry.getKey());
            slot.setStartTime(entry.getValue()[0]);
            slot.setEndTime(entry.getValue()[1]);
            return slot;
        }).toList();
        timeSlotRepository.saveAll(slots);
        return slots.size();
    }

    private Optional<CurriculumPlan> resolvePlan(List<CurriculumPlan> plans, Group group) {
        String directionCode = directionCodeFor(group);
        String level = normalizeLevel(group.getEducationLevel());
        String form = normalize(group.getStudyForm());
        return plans.stream()
                .filter(plan -> normalize(plan.getDirectionCode()).equals(directionCode))
                .filter(plan -> normalizeLevel(plan.getLevel()).isEmpty()
                        || normalizeLevel(plan.getLevel()).equals(level))
                .sorted(Comparator
                        .comparingInt((CurriculumPlan plan) -> formScore(plan.getEducationForm(), form))
                        .thenComparing(plan -> plan.getYear() == null ? Integer.MIN_VALUE : plan.getYear(),
                                Comparator.reverseOrder()))
                .findFirst();
    }

    private static int formScore(String actual, String wanted) {
        String value = normalize(actual);
        if (value.isEmpty()) return 1;
        return value.equals(wanted) ? 0 : 2;
    }

    private static String directionCodeFor(Group group) {
        boolean law = LAW_FACULTY.equals(group.getFaculty());
        boolean master = "MASTER".equals(group.getEducationLevel());
        boolean economics = group.getName().toUpperCase(Locale.ROOT).contains("Э");
        if (law) {
            return master ? "40.04.01" : "40.03.01";
        }
        if (economics) {
            return master ? "38.04.01" : "38.03.01";
        }
        return master ? "38.04.04" : "38.03.04";
    }

    private static String facultyFor(String groupName) {
        String value = groupName == null ? "" : groupName.toUpperCase(Locale.ROOT);
        if (value.contains("Ю")) return LAW_FACULTY;
        if (value.contains("Г") || value.contains("Э")) return GMU_ECON_FACULTY;
        return "Общий факультет";
    }

    private static Integer courseFor(String groupName) {
        if (groupName == null) return 1;
        for (String part : groupName.split("-")) {
            if (part.length() >= 2 && Character.isDigit(part.charAt(0)) && Character.isDigit(part.charAt(1))) {
                return Math.max(1, Character.getNumericValue(part.charAt(0)));
            }
        }
        return 1;
    }

    private static String studyFormFor(String groupName) {
        String value = groupName == null ? "" : groupName.toUpperCase(Locale.ROOT);
        if (value.startsWith("З")) return "Заочная";
        if (value.startsWith("ОЗ") || value.startsWith("В")) return "Очно-заочная";
        return "Очная";
    }

    private static String educationLevelFor(String groupName) {
        String value = groupName == null ? "" : groupName.toLowerCase(Locale.ROOT);
        for (String part : value.split("-")) {
            String letters = part.replaceAll("[^a-zа-я]", "");
            if (letters.isEmpty()) continue;
            if (letters.endsWith("м")) return "MASTER";
            if (letters.endsWith("б")) return "BACHELOR";
            if (letters.endsWith("с")) return "SPECIALIST";
        }
        return "BACHELOR";
    }

    private static TeacherName parseTeacher(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return new TeacherName("", "", "");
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

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String normalizeLevel(String value) {
        String normalized = normalize(value);
        if (normalized.isEmpty()) return "";
        if (normalized.contains("бакалавр") || normalized.equals("bachelor")) return "bachelor";
        if (normalized.contains("магистр") || normalized.equals("master")) return "master";
        if (normalized.contains("специал")) return "specialist";
        return normalized;
    }

    private record RoomSpec(String number, String building, int capacity) {
    }

    private record TeacherName(String lastName, String firstName, String middleName) {
    }
}
