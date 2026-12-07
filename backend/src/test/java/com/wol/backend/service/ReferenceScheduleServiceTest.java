package com.wol.backend.service;

import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.Teacher;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceScheduleServiceTest {

    private final ReferenceScheduleService service =
            new ReferenceScheduleService(JsonMapper.builder().build());

    @Test
    void loadsReferenceScheduleAndExtractsPatterns() {
        assertThat(service.records()).hasSize(301);
        assertThat(service.records())
                .anyMatch(record -> "ОБГ-41-3".equals(record.group()))
                .anyMatch(record -> "Спортзал".equals(record.room()))
                .anyMatch(record -> record.lessonType() == LessonType.LECTURE);

        assertThat(service.flowGroupsForSubject("Управление территориальным развитием"))
                .contains("ОБГ-41-3", "ОБГ-42-3");
        assertThat(service.teacherKeysForSubject("Управление территориальным развитием"))
                .isNotEmpty();
    }

    @Test
    void teacherKeyNormalizesInitials() {
        Teacher teacher = new Teacher();
        teacher.setLastName("Галина");
        teacher.setFirstName("Г.");
        teacher.setMiddleName("Ф.");

        assertThat(ReferenceScheduleService.teacherKey(teacher))
                .isEqualTo(ReferenceScheduleService.teacherKey("Галина Г.Ф."));
    }
}
