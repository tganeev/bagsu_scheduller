package com.wol.backend.service;

import com.wol.backend.entity.CurriculumEntry;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.CurriculumPlanItem;
import com.wol.backend.entity.Group;
import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.GroupRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ScheduleGeneratorServiceTest {

    @Autowired
    private ScheduleGeneratorService service;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private CurriculumPlanRepository planRepository;

    @Test
    void usesAbsolutePlanSemesterWhenCalendarSemesterIsRelative() {
        CurriculumPlan plan = plan();
        plan.addItem(item("Дисциплина первого семестра", 1, 72));
        plan.addItem(item("Дисциплина третьего семестра", 3, 72));
        planRepository.save(plan);

        Group group = group("СГТ-21-8", 2, plan);

        List<CurriculumEntry> curricula = service.buildCurricula(List.of(group), 1);

        assertThat(curricula)
                .extracting(entry -> entry.getSubject().getName())
                .containsExactly("Дисциплина третьего семестра");
    }

    @Test
    void mapsCalendarSemesterToPlanSemesterByCourse() {
        Group secondCourse = group("СГТ-21-7", 2, null);
        Group fourthCourse = group("СГТ-41-7", 4, null);

        assertThat(ScheduleGeneratorService.planSemesterFor(secondCourse, 1)).isEqualTo(3);
        assertThat(ScheduleGeneratorService.planSemesterFor(secondCourse, 2)).isEqualTo(4);
        assertThat(ScheduleGeneratorService.planSemesterFor(fourthCourse, 1)).isEqualTo(7);
    }

    private Group group(String name, int course, CurriculumPlan plan) {
        Group group = new Group();
        group.setName(name);
        group.setFaculty("Факультет генерации");
        group.setCourse(course);
        group.setStudyForm("Очная");
        group.setEducationLevel("BACHELOR");
        group.setCurriculumPlan(plan);
        return groupRepository.save(group);
    }

    private CurriculumPlan plan() {
        CurriculumPlan plan = new CurriculumPlan();
        plan.setDirectionCode("00.00.00");
        plan.setDirectionName("Направление генерации");
        plan.setEducationForm("Очная");
        plan.setYear(2026);
        return plan;
    }

    private CurriculumPlanItem item(String subject, int semester, int hours) {
        CurriculumPlanItem item = new CurriculumPlanItem();
        item.setItemIndex("Т." + semester);
        item.setSubjectName(subject);
        item.setSemester(semester);
        item.setTotalHours(hours);
        item.setLectureHours(hours);
        item.setPracticeHours(0);
        item.setLabHours(0);
        item.setSelfStudyHours(0);
        item.setControlHours(0);
        return item;
    }
}
