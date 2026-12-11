package com.wol.backend.service;

import com.wol.backend.dto.groups.GroupProgressResponse;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.CurriculumPlanItem;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.TeacherReport;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherReportRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class GroupProgressServiceTest {

    @Autowired
    private GroupProgressService service;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private CurriculumPlanRepository planRepository;
    @Autowired
    private SubjectRepository subjectRepository;
    @Autowired
    private TimeSlotRepository timeSlotRepository;
    @Autowired
    private ScheduleEntryRepository scheduleEntryRepository;
    @Autowired
    private TeacherReportRepository teacherReportRepository;

    @Test
    void calculatesPlanFactAndPromotesWhenYearPlanIsComplete() {
        CurriculumPlan plan = plan("Направление прогресса");
        Subject subject = subject("Дисциплина прогресса");
        TimeSlot slot = timeSlot(19);
        Group group = group("ТСТ-21-9", 2, plan);
        ScheduleEntry first = entry(group, subject, slot, LocalDate.now());
        entry(group, subject, slot, LocalDate.now());
        report(first, 2);

        var detail = service.get(group.getId());

        assertThat(detail.week().plannedHours()).isEqualTo(4);
        assertThat(detail.week().actualHours()).isEqualTo(2);
        assertThat(detail.week().plannedPercent()).isEqualTo(100);
        assertThat(detail.week().executionPercent()).isEqualTo(50);
        assertThat(detail.year().plannedPercent()).isEqualTo(100);
        assertThat(detail.year().actualPercent()).isEqualTo(50);
        assertThat(detail.canPromote()).isTrue();
        assertThat(detail.items()).hasSize(2);
        assertThat(detail.items().getFirst().plannedHours()).isEqualTo(4);
        assertThat(detail.items().getFirst().actualHours()).isEqualTo(2);

        var promoted = service.promote(group.getId());

        assertThat(promoted.course()).isEqualTo(3);
        assertThat(promoted.name()).isEqualTo("ТСТ-31-9");
    }

    @Test
    void deletesGroupWithScheduleEntriesAndReports() {
        CurriculumPlan plan = plan("Направление удаления");
        Subject subject = subject("Дисциплина удаления");
        TimeSlot slot = timeSlot(21);
        Group group = group("УДЛ-21-1", 2, plan);
        ScheduleEntry entry = entry(group, subject, slot, LocalDate.now());
        report(entry, 2);

        service.delete(group.getId());

        assertThat(groupRepository.findById(group.getId())).isEmpty();
        assertThat(scheduleEntryRepository.findByGroupId(group.getId())).isEmpty();
        assertThat(teacherReportRepository.findByScheduleEntryIdIn(java.util.List.of(entry.getId()))).isEmpty();
    }

    @Test
    void rejectsPromotionWhenYearPlanIsBelowThreshold() {
        CurriculumPlan plan = planWithHours("Направление с большим планом", 100);
        Subject subject = subject("Дисциплина с большим планом");
        TimeSlot slot = timeSlot(20);
        Group group = group("БОЛ-21-1", 2, plan);
        entry(group, subject, slot, LocalDate.now());

        assertThatThrownBy(() -> service.promote(group.getId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("95");
    }

    private Group group(String name, int course, CurriculumPlan plan) {
        Group group = new Group();
        group.setName(name);
        group.setFaculty("Факультет прогресса");
        group.setCourse(course);
        group.setStudyForm("Очная");
        group.setCurriculumPlan(plan);
        return groupRepository.save(group);
    }

    private CurriculumPlan plan(String directionName) {
        return planWithHours(directionName, 2);
    }

    private CurriculumPlan planWithHours(String directionName, int hours) {
        CurriculumPlan plan = new CurriculumPlan();
        plan.setDirectionCode("00.00.00");
        plan.setDirectionName(directionName);
        plan.setEducationForm("Очная");
        plan.setYear(2026);
        plan.addItem(item(3, hours));
        plan.addItem(item(4, hours));
        return planRepository.save(plan);
    }

    private CurriculumPlanItem item(int semester, int hours) {
        CurriculumPlanItem item = new CurriculumPlanItem();
        item.setItemIndex("Т." + semester);
        item.setSubjectName("Дисциплина прогресса");
        item.setDepartment("Кафедра прогресса");
        item.setSemester(semester);
        item.setModuleType("Обязательная");
        item.setCredits(1);
        item.setTotalHours(hours);
        item.setLectureHours(hours);
        item.setPracticeHours(0);
        item.setLabHours(0);
        item.setSelfStudyHours(0);
        item.setControlHours(0);
        item.setAssessmentForm("Зачет");
        return item;
    }

    private Subject subject(String name) {
        Subject subject = new Subject();
        subject.setName(name);
        return subjectRepository.save(subject);
    }

    private TimeSlot timeSlot(int pairNumber) {
        TimeSlot slot = new TimeSlot();
        slot.setPairNumber(pairNumber);
        slot.setStartTime(LocalTime.of(18, 0));
        slot.setEndTime(LocalTime.of(19, 30));
        return timeSlotRepository.save(slot);
    }

    private ScheduleEntry entry(Group group, Subject subject, TimeSlot slot, LocalDate date) {
        ScheduleEntry entry = new ScheduleEntry();
        entry.setGroup(group);
        entry.setSubject(subject);
        entry.setTimeSlot(slot);
        entry.setDate(date);
        entry.setLessonType(LessonType.PRACTICE);
        return scheduleEntryRepository.save(entry);
    }

    private void report(ScheduleEntry entry, int actualHours) {
        TeacherReport report = new TeacherReport();
        report.setScheduleEntry(entry);
        report.setDate(entry.getDate());
        report.setConducted(true);
        report.setActualHours(actualHours);
        teacherReportRepository.save(report);
    }
}
