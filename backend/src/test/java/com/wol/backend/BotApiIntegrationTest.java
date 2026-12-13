package com.wol.backend;

import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.PublicScheduleSettings;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.PublicScheduleSettingsRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.ScheduleVersionRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.bot.rate-limit-per-minute=1000")
@AutoConfigureMockMvc
@Transactional
class BotApiIntegrationTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private TeacherRepository teacherRepository;
    @Autowired
    private SubjectRepository subjectRepository;
    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private TimeSlotRepository timeSlotRepository;
    @Autowired
    private ScheduleVersionRepository versionRepository;
    @Autowired
    private ScheduleEntryRepository entryRepository;
    @Autowired
    private PublicScheduleSettingsRepository settingsRepository;

    @BeforeEach
    void enableBotApi() {
        PublicScheduleSettings settings = settingsRepository.findById(1L).orElseGet(() -> {
            PublicScheduleSettings created = new PublicScheduleSettings();
            created.setId(1L);
            return created;
        });
        settings.setBotApiEnabled(true);
        settingsRepository.save(settings);
    }

    @Test
    void servesGroupDayWeekAndTeacherScheduleWithRussianText() throws Exception {
        Fixture fixture = fixture();

        mockMvc.perform(get("/api/public/bot/groups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'БОТ-11-1')]").exists());

        mockMvc.perform(get("/api/public/bot/schedule/day")
                        .param("groupId", fixture.group().getId().toString())
                        .param("date", MONDAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group").value("БОТ-11-1"))
                .andExpect(jsonPath("$.dayOfWeek").value("Понедельник"))
                .andExpect(jsonPath("$.lessons", hasSize(1)))
                .andExpect(jsonPath("$.lessons[0].subject").value("Информатика"))
                .andExpect(jsonPath("$.lessons[0].teacher").value("Иванов И.И."))
                .andExpect(jsonPath("$.lessons[0].room").value("777"))
                .andExpect(jsonPath("$.lessons[0].type").value("ПЗ"));

        mockMvc.perform(get("/api/public/bot/schedule/day")
                        .param("groupId", fixture.group().getId().toString())
                        .param("date", MONDAY.toString())
                        .param("format", "text"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("📅 БОТ-11-1 | Понедельник, 14 декабря")))
                .andExpect(content().string(containsString("📚 Информатика (ПЗ)")))
                .andExpect(content().string(containsString("👨‍🏫 Иванов И.И. | 🚪 ауд. 777")));

        mockMvc.perform(get("/api/public/bot/schedule/week")
                        .param("groupId", fixture.group().getId().toString())
                        .param("startDate", MONDAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[0].date").value(MONDAY.toString()))
                .andExpect(jsonPath("$[6].date").value(MONDAY.plusDays(6).toString()));

        mockMvc.perform(get("/api/public/bot/schedule/teacher")
                        .param("teacherId", fixture.teacher().getId().toString())
                        .param("date", MONDAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teacher").value("Иванов И.И."))
                .andExpect(jsonPath("$.lessons[0].group").value("БОТ-11-1"));
    }

    @Test
    void returnsForbiddenWhenBotApiIsDisabled() throws Exception {
        PublicScheduleSettings settings = settingsRepository.findById(1L).orElseThrow();
        settings.setBotApiEnabled(false);
        settingsRepository.save(settings);

        mockMvc.perform(get("/api/public/bot/groups"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Bot API отключён в настройках системы"));
    }

    @Test
    void returnsBadRequestForInvalidDate() throws Exception {
        mockMvc.perform(get("/api/public/bot/schedule/day")
                        .param("groupId", UUID.randomUUID().toString())
                        .param("date", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректное значение параметра запроса"));
    }

    @Test
    void exposesOpenApiDocumentWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/public/bot/groups']").exists())
                .andExpect(jsonPath("$.paths['/api/public/bot/schedule/day']").exists())
                .andExpect(jsonPath("$.paths['/api/public/bot/schedule/week']").exists())
                .andExpect(jsonPath("$.paths['/api/public/bot/schedule/teacher']").exists());
    }

    private Fixture fixture() {
        Group group = new Group();
        group.setName("БОТ-11-1");
        group.setFaculty("Тестовый факультет");
        group.setCourse(1);
        group.setStudyForm("Очная");
        group = groupRepository.save(group);

        Teacher teacher = new Teacher();
        teacher.setLastName("Иванов");
        teacher.setFirstName("Иван");
        teacher.setMiddleName("Иванович");
        teacher.setDepartment("Тестовая кафедра");
        teacher = teacherRepository.save(teacher);

        Subject subject = new Subject();
        subject.setName("Информатика");
        subject = subjectRepository.save(subject);

        Room room = new Room();
        room.setNumber("777");
        room = roomRepository.save(room);

        TimeSlot slot = new TimeSlot();
        slot.setPairNumber(42);
        slot.setStartTime(LocalTime.of(8, 30));
        slot.setEndTime(LocalTime.of(10, 0));
        slot = timeSlotRepository.save(slot);

        ScheduleVersion version = new ScheduleVersion();
        version.setName("Bot API test " + UUID.randomUUID());
        version.setStatus(ScheduleStatus.PUBLISHED);
        version.setIsActive(true);
        version = versionRepository.save(version);

        ScheduleEntry entry = new ScheduleEntry();
        entry.setVersion(version);
        entry.setDate(MONDAY);
        entry.setTimeSlot(slot);
        entry.setGroup(group);
        entry.setSubject(subject);
        entry.setTeacher(teacher);
        entry.setRoom(room);
        entry.setLessonType(LessonType.PRACTICE);
        entry.setStatus(ScheduleStatus.PUBLISHED);
        entryRepository.save(entry);

        return new Fixture(group, teacher);
    }

    private record Fixture(Group group, Teacher teacher) {
    }
}
