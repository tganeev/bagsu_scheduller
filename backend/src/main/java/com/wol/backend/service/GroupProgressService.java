package com.wol.backend.service;

import com.wol.backend.dto.groups.GroupCurriculumResponse;
import com.wol.backend.dto.groups.GroupProgressResponse;
import com.wol.backend.dto.groups.GroupProgressResponse.Item;
import com.wol.backend.dto.groups.GroupProgressResponse.Period;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.CurriculumPlanItem;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.TeacherReport;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TeacherReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class GroupProgressService {

    private final GroupRepository groupRepository;
    private final CurriculumPlanRepository curriculumPlanRepository;
    private final CurriculumRepository curriculumRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final TeacherReportRepository teacherReportRepository;
    private final GroupDeletionService groupDeletionService;

    public GroupProgressService(GroupRepository groupRepository,
                                CurriculumPlanRepository curriculumPlanRepository,
                                CurriculumRepository curriculumRepository,
                                ScheduleEntryRepository scheduleEntryRepository,
                                TeacherReportRepository teacherReportRepository,
                                GroupDeletionService groupDeletionService) {
        this.groupRepository = groupRepository;
        this.curriculumPlanRepository = curriculumPlanRepository;
        this.curriculumRepository = curriculumRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.teacherReportRepository = teacherReportRepository;
        this.groupDeletionService = groupDeletionService;
    }

    @Transactional(readOnly = true)
    public List<GroupProgressResponse.Summary> list() {
        return list(null, null);
    }

    @Transactional(readOnly = true)
    public List<GroupProgressResponse.Summary> list(String level, String form) {
        LocalDate today = LocalDate.now();
        return groupRepository.findAllByOrderByNameAsc().stream()
                .filter(group -> level == null || level.isBlank() || level.equalsIgnoreCase(group.getEducationLevel()))
                .filter(group -> form == null || form.isBlank() || form.equalsIgnoreCase(group.getStudyForm()))
                .map(group -> toSummary(group, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public GroupProgressResponse.Detail get(UUID id) {
        return toDetail(find(id), LocalDate.now());
    }

    @Transactional(readOnly = true)
    public GroupCurriculumResponse.Curriculum curriculum(UUID id) {
        Group group = find(id);
        LocalDate today = LocalDate.now();
        PlanData plan = planData(group, today);
        if (plan.planId() == null) {
            return new GroupCurriculumResponse.Curriculum(List.of());
        }

        List<ScheduleEntry> entries = scheduleEntryRepository.findPublishedByGroupId(group.getId());
        Map<UUID, Integer> actualByEntry = actualHoursByEntry(group.getId());
        int course = safeCourse(group.getCourse());

        List<GroupCurriculumResponse.Row> rows = new ArrayList<>();
        for (PlanItemData item : plan.items()) {
            LocalDate start = semesterStart(item.semester(), course, today);
            LocalDate end = semesterEnd(item.semester(), course, today);

            int planLecture = 0;
            int planPractice = 0;
            int planTotal = 0;
            int factLecture = 0;
            int factPractice = 0;
            int factTotal = 0;
            for (ScheduleEntry entry : entries) {
                if (!within(entry, start, end) || !sameSubject(entry, item.subjectName())) {
                    continue;
                }
                int planned = hours(entry);
                int actual = actualByEntry.getOrDefault(entry.getId(), 0);
                planTotal += planned;
                factTotal += actual;
                if (entry.getLessonType() == LessonType.LECTURE) {
                    planLecture += planned;
                    factLecture += actual;
                } else if (entry.getLessonType() == LessonType.PRACTICE
                        || entry.getLessonType() == LessonType.LAB) {
                    planPractice += planned;
                    factPractice += actual;
                }
            }

            int normTotal = safe(item.totalHours());
            GroupCurriculumResponse.Hours norm = new GroupCurriculumResponse.Hours(
                    normTotal,
                    safe(item.lectureHours()),
                    safe(item.practiceHours()) + safe(item.labHours()),
                    safe(item.selfStudyHours()),
                    safe(item.controlHours()));
            GroupCurriculumResponse.Hours planHours = new GroupCurriculumResponse.Hours(
                    planTotal, planLecture, planPractice, 0, 0);
            GroupCurriculumResponse.Hours factHours = new GroupCurriculumResponse.Hours(
                    factTotal, factLecture, factPractice, 0, 0);

            rows.add(new GroupCurriculumResponse.Row(
                    item.id(), item.index(), item.subjectName(), item.department(), item.semester(),
                    item.moduleType(), safe(item.credits()), item.assessmentForm(),
                    norm, planHours, factHours, percent(factTotal, planTotal)));
        }
        return new GroupCurriculumResponse.Curriculum(List.copyOf(rows));
    }

    @Transactional
    public GroupProgressResponse.Detail create(GroupProgressResponse.UpsertRequest request) {
        Group group = new Group();
        apply(group, request);
        return toDetail(groupRepository.save(group), LocalDate.now());
    }

    @Transactional
    public GroupProgressResponse.Detail update(UUID id, GroupProgressResponse.UpsertRequest request) {
        Group group = find(id);
        apply(group, request);
        return toDetail(groupRepository.save(group), LocalDate.now());
    }

    @Transactional
    public void delete(UUID id) {
        groupDeletionService.delete(id);
    }

    @Transactional
    public GroupProgressResponse.Detail promote(UUID id) {
        Group group = find(id);
        LocalDate today = LocalDate.now();
        PlanData plan = planData(group, today);
        if (plan.planId() == null) {
            throw new IllegalArgumentException("Группе не назначен учебный план");
        }

        Computation computation = compute(group, today, plan);
        Period year = computation.year();
        if (year.totalPlanHours() <= 0) {
            throw new IllegalArgumentException("В учебном плане нет часов для текущего учебного года");
        }
        if (year.plannedPercent() < 95) {
            throw new IllegalArgumentException(
                    "Перевод доступен при выполнении плана учебного года не менее 95%");
        }

        int newCourse = safeCourse(group.getCourse()) + 1;
        if (newCourse > 6) {
            throw new IllegalArgumentException("Группа уже находится на последнем курсе");
        }
        String newName = promotedName(group.getName(), newCourse);
        group.setCourse(newCourse);
        group.setName(newName);
        return toDetail(groupRepository.save(group), today);
    }

    private Group find(UUID id) {
        return groupRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Group not found"));
    }

    private void apply(Group group, GroupProgressResponse.UpsertRequest request) {
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Укажите название группы");
        }
        String faculty = request.faculty() == null ? "" : request.faculty().trim();
        if (faculty.isEmpty()) {
            throw new IllegalArgumentException("Укажите факультет");
        }
        int course = request.course() == null ? 0 : request.course();
        if (course < 1 || course > 6) {
            throw new IllegalArgumentException("Курс должен быть от 1 до 6");
        }
        String studyForm = request.studyForm() == null ? "" : request.studyForm().trim();
        String educationLevel = request.educationLevel() == null ? "" : request.educationLevel().trim().toUpperCase(java.util.Locale.ROOT);
        if (educationLevel.isEmpty()) {
            educationLevel = "BACHELOR";
        }
        if (!educationLevel.equals("BACHELOR") && !educationLevel.equals("MASTER")) {
            throw new IllegalArgumentException("Уровень образования должен быть Бакалавриат или Магистратура");
        }
        group.setName(name);
        group.setFaculty(faculty);
        group.setCourse(course);
        group.setStudyForm(studyForm.isEmpty() ? "Очная" : studyForm);
        group.setEducationLevel(educationLevel);
        group.setCurriculumPlan(request.curriculumPlanId() == null
                ? null
                : curriculumPlanRepository.findById(request.curriculumPlanId())
                        .orElseThrow(() -> new NotFoundException("Учебный план не найден")));
        if (group.getCurriculumPlan() != null && group.getId() != null) {
            curriculumRepository.deleteByGroupId(group.getId());
        }
    }

    private GroupProgressResponse.Summary toSummary(Group group, LocalDate today) {
        PlanData plan = planData(group, today);
        Computation computation = compute(group, today, plan);
        return new GroupProgressResponse.Summary(
                group.getId(), group.getName(), group.getFaculty(), group.getCourse(), group.getStudyForm(), group.getEducationLevel(),
                plan.planId(), plan.code(), plan.name(), plan.profile(), plan.educationForm(), plan.year(),
                currentSemester(safeCourse(group.getCourse()), today),
                computation.week(), computation.semester(), computation.year(), computation.total(),
                canPromote(plan, computation.year()));
    }

    private GroupProgressResponse.Detail toDetail(Group group, LocalDate today) {
        PlanData plan = planData(group, today);
        Computation computation = compute(group, today, plan);
        return new GroupProgressResponse.Detail(
                group.getId(), group.getName(), group.getFaculty(), group.getCourse(), group.getStudyForm(), group.getEducationLevel(),
                plan.planId(), plan.code(), plan.name(), plan.profile(), plan.educationForm(), plan.year(),
                currentSemester(safeCourse(group.getCourse()), today),
                computation.week(), computation.semester(), computation.year(), computation.total(),
                canPromote(plan, computation.year()), computation.items());
    }

    private boolean canPromote(PlanData plan, Period year) {
        return plan.planId() != null && year.totalPlanHours() > 0 && year.plannedPercent() >= 95;
    }

    private Computation compute(Group group, LocalDate today, PlanData plan) {
        if (plan.planId() == null) {
            Period empty = new Period(0, 0, 0, 0, 0, 0);
            return new Computation(empty, empty, empty, empty, List.of());
        }
        List<ScheduleEntry> entries = scheduleEntryRepository.findPublishedByGroupId(group.getId());
        Map<UUID, Integer> actualByEntry = actualHoursByEntry(group.getId());

        int course = safeCourse(group.getCourse());
        int currentSemester = currentSemester(course, today);
        LocalDate academicStart = academicYearStart(today);
        LocalDate academicEnd = academicStart.plusYears(1).minusDays(1);
        LocalDate semesterStart = semesterStart(currentSemester, course, today);
        LocalDate semesterEnd = semesterEnd(currentSemester, course, today);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        int weekPlanned = plannedHours(entries, weekStart, weekEnd);
        Period week = period(entries, actualByEntry, weekStart, weekEnd, weekPlanned);

        int semesterCapacity = capacity(plan.items(), List.of(currentSemester));
        Period semester = period(entries, actualByEntry, semesterStart, semesterEnd, semesterCapacity);

        List<Integer> courseSemesters = List.of(course * 2 - 1, course * 2);
        int yearCapacity = capacity(plan.items(), courseSemesters);
        Period year = period(entries, actualByEntry, academicStart, academicEnd, yearCapacity);

        int totalCapacity = capacity(plan.items(), null);
        Period total = period(entries, actualByEntry, null, null, totalCapacity);

        List<Item> items = new ArrayList<>();
        for (PlanItemData item : plan.items()) {
            LocalDate start = semesterStart(item.semester(), course, today);
            LocalDate end = semesterEnd(item.semester(), course, today);
            int planned = plannedHours(entries, start, end, item.subjectName());
            int actual = actualHours(entries, actualByEntry, start, end, item.subjectName());
            int capacity = safe(item.totalHours());
            items.add(new Item(
                    item.id(), item.index(), item.subjectName(), item.department(), item.semester(),
                    item.moduleType(), safe(item.credits()), capacity, safe(item.lectureHours()),
                    safe(item.practiceHours()), safe(item.labHours()), safe(item.selfStudyHours()),
                    safe(item.controlHours()), item.assessmentForm(), planned, actual,
                    percent(planned, capacity), percent(actual, capacity), percent(actual, planned)));
        }
        return new Computation(week, semester, year, total, List.copyOf(items));
    }

    private Map<UUID, Integer> actualHoursByEntry(UUID groupId) {
        Map<UUID, Integer> result = new HashMap<>();
        for (TeacherReport report : teacherReportRepository.findByScheduleEntryGroupIdAndConductedTrue(groupId)) {
            if (report.getScheduleEntry() == null || report.getScheduleEntry().getId() == null) continue;
            result.merge(report.getScheduleEntry().getId(), safe(report.getActualHours()), Integer::sum);
        }
        return result;
    }

    private Period period(List<ScheduleEntry> entries,
                          Map<UUID, Integer> actualByEntry,
                          LocalDate start,
                          LocalDate end,
                          int capacity) {
        int planned = plannedHours(entries, start, end);
        int actual = actualHours(entries, actualByEntry, start, end, null);
        return new Period(planned, actual, capacity,
                percent(planned, capacity), percent(actual, capacity), percent(actual, planned));
    }

    private int plannedHours(List<ScheduleEntry> entries, LocalDate start, LocalDate end) {
        int total = 0;
        for (ScheduleEntry entry : entries) {
            if (within(entry, start, end)) total += hours(entry);
        }
        return total;
    }

    private int plannedHours(List<ScheduleEntry> entries, LocalDate start, LocalDate end, String subjectName) {
        int total = 0;
        for (ScheduleEntry entry : entries) {
            if (within(entry, start, end) && sameSubject(entry, subjectName)) total += hours(entry);
        }
        return total;
    }

    private int actualHours(List<ScheduleEntry> entries,
                            Map<UUID, Integer> actualByEntry,
                            LocalDate start,
                            LocalDate end,
                            String subjectName) {
        int total = 0;
        for (ScheduleEntry entry : entries) {
            if (!within(entry, start, end)) continue;
            if (subjectName != null && !sameSubject(entry, subjectName)) continue;
            total += actualByEntry.getOrDefault(entry.getId(), 0);
        }
        return total;
    }

    private boolean sameSubject(ScheduleEntry entry, String subjectName) {
        return entry.getSubject() != null
                && normalize(entry.getSubject().getName()).equals(normalize(subjectName));
    }

    private boolean within(ScheduleEntry entry, LocalDate start, LocalDate end) {
        if (entry.getDate() == null) return false;
        if (start != null && entry.getDate().isBefore(start)) return false;
        return end == null || !entry.getDate().isAfter(end);
    }

    private int hours(ScheduleEntry entry) {
        if (entry.getTimeSlot() == null
                || entry.getTimeSlot().getStartTime() == null
                || entry.getTimeSlot().getEndTime() == null) {
            return 2;
        }
        long minutes = Duration.between(entry.getTimeSlot().getStartTime(), entry.getTimeSlot().getEndTime()).toMinutes();
        if (minutes <= 0) return 2;
        return Math.max(1, (int) Math.round(minutes / 45.0));
    }

    private int capacity(List<PlanItemData> items, List<Integer> semesters) {
        int total = 0;
        for (PlanItemData item : items) {
            if (semesters == null || semesters.contains(item.semester())) {
                total += safe(item.totalHours());
            }
        }
        return total;
    }

    private PlanData planData(Group group, LocalDate today) {
        CurriculumPlan plan = group.getCurriculumPlan();
        if (plan != null) {
            List<PlanItemData> items = plan.getItems().stream()
                    .map(item -> new PlanItemData(
                            item.getId(), item.getItemIndex(), item.getSubjectName(), item.getDepartment(),
                            safe(item.getSemester()), item.getModuleType(), item.getCredits(), item.getTotalHours(),
                            item.getLectureHours(), item.getPracticeHours(), item.getLabHours(),
                            item.getSelfStudyHours(), item.getControlHours(), item.getAssessmentForm()))
                    .toList();
            return new PlanData(plan.getId(), plan.getDirectionCode(), plan.getDirectionName(),
                    plan.getProfile(), plan.getEducationForm(), plan.getYear(), items);
        }

        // Legacy curriculum entries are not considered an assigned учебный план.
        return new PlanData(null, null, null, null, group.getStudyForm(), null, List.of());
    }


    private int currentSemester(int course, LocalDate today) {
        Month month = today.getMonth();
        boolean autumn = month == Month.SEPTEMBER || month == Month.OCTOBER || month == Month.NOVEMBER
                || month == Month.DECEMBER || month == Month.JANUARY;
        return course * 2 - (autumn ? 1 : 0);
    }

    private LocalDate academicYearStart(LocalDate today) {
        int year = today.getYear();
        return today.getMonth().getValue() >= Month.SEPTEMBER.getValue()
                ? LocalDate.of(year, 9, 1)
                : LocalDate.of(year - 1, 9, 1);
    }

    private LocalDate semesterStart(int semester, int groupCourse, LocalDate today) {
        int academicStartYear = academicYearStart(today).getYear();
        int studyYear = academicStartYear - (groupCourse - courseOfSemester(semester));
        return semester % 2 == 1
                ? LocalDate.of(studyYear, 9, 1)
                : LocalDate.of(studyYear + 1, 2, 1);
    }

    private LocalDate semesterEnd(int semester, int groupCourse, LocalDate today) {
        int academicStartYear = academicYearStart(today).getYear();
        int studyYear = academicStartYear - (groupCourse - courseOfSemester(semester));
        return semester % 2 == 1
                ? LocalDate.of(studyYear + 1, 1, 31)
                : LocalDate.of(studyYear + 1, 6, 30);
    }

    private int courseOfSemester(int semester) {
        return Math.max(1, (semester + 1) / 2);
    }

    private String promotedName(String name, int newCourse) {
        String value = name == null ? "" : name;
        int dash = value.indexOf('-');
        if (dash < 0) {
            throw new IllegalArgumentException("Название группы не содержит курс в формате ОБГ-21-3");
        }
        int digit = -1;
        for (int index = dash + 1; index < value.length(); index++) {
            if (Character.isDigit(value.charAt(index))) {
                digit = index;
                break;
            }
        }
        if (digit < 0) {
            throw new IllegalArgumentException("Название группы не содержит курс в формате ОБГ-21-3");
        }
        return value.substring(0, digit) + newCourse + value.substring(digit + 1);
    }

    private int percent(int value, int total) {
        if (total <= 0) return 0;
        return (int) Math.round(value * 100.0 / total);
    }

    private int safeCourse(Integer course) {
        return course == null || course < 1 ? 1 : course;
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record PlanItemData(
            UUID id,
            String index,
            String subjectName,
            String department,
            int semester,
            String moduleType,
            Integer credits,
            Integer totalHours,
            Integer lectureHours,
            Integer practiceHours,
            Integer labHours,
            Integer selfStudyHours,
            Integer controlHours,
            String assessmentForm
    ) {
    }

    private record PlanData(
            UUID planId,
            String code,
            String name,
            String profile,
            String educationForm,
            Integer year,
            List<PlanItemData> items
    ) {
    }

    private record Computation(
            Period week,
            Period semester,
            Period year,
            Period total,
            List<Item> items
    ) {
    }
}
