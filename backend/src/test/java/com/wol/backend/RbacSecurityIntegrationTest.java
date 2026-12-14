package com.wol.backend;

import com.wol.backend.entity.Teacher;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RbacSecurityIntegrationTest {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TeacherRepository teacherRepository;
    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void linkDemoTeacher() {
        Teacher teacher = teacherRepository.findAll().stream().findFirst().orElseGet(() -> {
            Teacher created = new Teacher();
            created.setLastName("Тестов");
            created.setFirstName("Преподаватель");
            created.setMiddleName("Тестович");
            created.setDepartment("Тестовая кафедра");
            return teacherRepository.save(created);
        });
        userRepository.findByEmail("teacher").ifPresent(user -> {
            if (user.getTeacher() == null) {
                user.setTeacher(teacher);
                userRepository.save(user);
            }
        });
    }

    @Test
    void seedsDemoRolesAndReturnsPermissions() throws Exception {
        login("admin", "admin")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.permissions.length()").value(17))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("VERSION_MANAGEMENT")));

        login("scheduler", "scheduler")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SCHEDULER"))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("SCHEDULE_BUILDER")))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("VERSION_MANAGEMENT")))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem("SETTINGS"))));

        login("dean", "dean")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DEAN"))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("WORKLOAD")));

        login("teacher", "teacher")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.teacherId").isNotEmpty())
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.contains("TEACHER_DASHBOARD")));
    }

    @Test
    void appliesRoleBasedAccessToStaffEndpoints() throws Exception {
        String adminToken = tokenFor("admin", "admin");
        String schedulerToken = tokenFor("scheduler", "scheduler");
        String deanToken = tokenFor("dean", "dean");
        String teacherToken = tokenFor("teacher", "teacher");

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + schedulerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/conducted-schedule").header("Authorization", "Bearer " + deanToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/conducted-schedule").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/teacher/schedule").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/teacher/schedule").header("Authorization", "Bearer " + schedulerToken))
                .andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.ResultActions login(String login, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + login + "\",\"password\":\"" + password + "\"}"));
    }

    private String tokenFor(String login, String password) throws Exception {
        MvcResult result = login(login, password)
                .andExpect(status().isOk())
                .andReturn();
        Matcher matcher = TOKEN_PATTERN.matcher(result.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
