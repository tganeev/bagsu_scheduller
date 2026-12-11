package com.wol.backend.service;

import com.wol.backend.dto.CurriculumItem;
import com.wol.backend.dto.CurriculumRequest;
import com.wol.backend.dto.CurriculumResponse;
import com.wol.backend.dto.DashboardStatsResponse;
import com.wol.backend.dto.WorkloadItem;
import com.wol.backend.entity.CurriculumEntry;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdminService {

    private static final int WEEKLY_PAIR_LIMIT = 10;

    private final GroupRepository groupRepository;
    private final TeacherRepository teacherRepository;
    private final SubjectRepository subjectRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final CurriculumRepository curriculumRepository;

    public AdminService(GroupRepository groupRepository,
                        TeacherRepository teacherRepository,
                        SubjectRepository subjectRepository,
                        ScheduleEntryRepository scheduleEntryRepository,
                        CurriculumRepository curriculumRepository) {
        this.groupRepository = groupRepository;
        this.teacherRepository = teacherRepository;
        this.subjectRepository = subjectRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.curriculumRepository = curriculumRepository;
    }

    @Transactional(readOnly = true)
    public DashboardStatsResponse getDashboardStats() {
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate saturday = monday.plusDays(5);
        List<ScheduleEntry> weekEntries = scheduleEntryRepository.findByDateBetween(monday, saturday);

        Map<UUID, Long> teacherPairs = weekEntries.stream()
                .filter(entry -> entry.getTeacher() != null)
                .collect(Collectors.groupingBy(entry -> entry.getTeacher().getId(), Collectors.counting()));

        List<DashboardStatsResponse.ChartPoint> teacherWorkload = teacherPairs.entrySet().stream()
                .map(entry -> {
                    Teacher teacher = teacherRepository.findById(entry.getKey()).orElse(null);
                    String name = teacher == null ? "—" : fullName(teacher);
                    return new DashboardStatsResponse.ChartPoint(name, entry.getValue());
                })
                .sorted(Comparator.comparingLong(DashboardStatsResponse.ChartPoint::value).reversed())
                .toList();

        Map<LessonType, Long> typePairs = weekEntries.stream()
                .filter(entry -> entry.getLessonType() != null)
                .collect(Collectors.groupingBy(ScheduleEntry::getLessonType, Collectors.counting()));
        List<DashboardStatsResponse.ChartPoint> lessonTypes = List.of(
                new DashboardStatsResponse.ChartPoint("ЛК", typePairs.getOrDefault(LessonType.LECTURE, 0L)),
                new DashboardStatsResponse.ChartPoint("ПЗ", typePairs.getOrDefault(LessonType.PRACTICE, 0L)),
                new DashboardStatsResponse.ChartPoint("ЛАБ", typePairs.getOrDefault(LessonType.LAB, 0L))
        );

        Map<DayOfWeek, Long> dayPairs = weekEntries.stream()
                .filter(entry -> entry.getDate() != null)
                .collect(Collectors.groupingBy(entry -> entry.getDate().getDayOfWeek(), Collectors.counting()));
        List<DashboardStatsResponse.ChartPoint> dayLoad = List.of(
                new DashboardStatsResponse.ChartPoint("Пн", dayPairs.getOrDefault(DayOfWeek.MONDAY, 0L)),
                new DashboardStatsResponse.ChartPoint("Вт", dayPairs.getOrDefault(DayOfWeek.TUESDAY, 0L)),
                new DashboardStatsResponse.ChartPoint("Ср", dayPairs.getOrDefault(DayOfWeek.WEDNESDAY, 0L)),
                new DashboardStatsResponse.ChartPoint("Чт", dayPairs.getOrDefault(DayOfWeek.THURSDAY, 0L)),
                new DashboardStatsResponse.ChartPoint("Пт", dayPairs.getOrDefault(DayOfWeek.FRIDAY, 0L)),
                new DashboardStatsResponse.ChartPoint("Сб", dayPairs.getOrDefault(DayOfWeek.SATURDAY, 0L))
        );

        List<DashboardStatsResponse.CurriculumDeficit> deficits = new ArrayList<>();
        for (CurriculumEntry curriculum : curriculumRepository.findAll()) {
            CurriculumItem item = toCurriculumItem(curriculum);
            if (item.deficitHours() > 0) {
                deficits.add(new DashboardStatsResponse.CurriculumDeficit(
                        curriculum.getGroup().getId(),
                        curriculum.getGroup().getName(),
                        curriculum.getSubject().getId(),
                        curriculum.getSubject().getName(),
                        item.totalHours(),
                        item.actualTotalHours(),
                        item.deficitHours()
                ));
            }
        }
        deficits.sort(Comparator.comparingInt(DashboardStatsResponse.CurriculumDeficit::deficit).reversed());

        List<DashboardStatsResponse.TeacherOverload> overloaded = teacherPairs.entrySet().stream()
                .map(entry -> {
                    Teacher teacher = teacherRepository.findById(entry.getKey()).orElse(null);
                    int limit = normFor(teacher);
                    return Map.entry(entry, limit);
                })
                .filter(entry -> entry.getKey().getValue() > entry.getValue())
                .map(entry -> {
                    Teacher teacher = teacherRepository.findById(entry.getKey().getKey()).orElse(null);
                    String name = teacher == null ? "—" : fullName(teacher);
                    return new DashboardStatsResponse.TeacherOverload(
                            entry.getKey().getKey(), name, entry.getKey().getValue(), entry.getValue());
                })
                .sorted(Comparator.comparingLong(DashboardStatsResponse.TeacherOverload::pairs).reversed())
                .toList();

        return new DashboardStatsResponse(
                groupRepository.count(),
                teacherRepository.count(),
                weekEntries.size(),
                teacherWorkload,
                lessonTypes,
                dayLoad,
                deficits,
                overloaded
        );
    }

    @Transactional(readOnly = true)
    public List<String> getFaculties(String level, String form) {
        return groupRepository.findAll().stream()
                .filter(group -> level == null || level.isBlank() || level.equalsIgnoreCase(group.getEducationLevel()))
                .filter(group -> form == null || form.isBlank() || form.equalsIgnoreCase(group.getStudyForm()))
                .map(Group::getFaculty)
                .filter(f -> f != null && !f.isBlank())
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WorkloadItem> getWorkload() {
        List<ScheduleEntry> entries = scheduleEntryRepository.findAll();
        Map<UUID, List<ScheduleEntry>> byTeacher = entries.stream()
                .filter(entry -> entry.getTeacher() != null)
                .collect(Collectors.groupingBy(entry -> entry.getTeacher().getId()));

        return teacherRepository.findAll().stream()
                .map(teacher -> {
                    List<ScheduleEntry> teacherEntries = byTeacher.getOrDefault(teacher.getId(), List.of());
                    long lecture = countType(teacherEntries, LessonType.LECTURE);
                    long practice = countType(teacherEntries, LessonType.PRACTICE);
                    long lab = countType(teacherEntries, LessonType.LAB);
                    long total = teacherEntries.size();
                    long weeks = teacherEntries.stream()
                            .filter(entry -> entry.getDate() != null)
                            .map(entry -> entry.getDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
                            .distinct()
                            .count();
                    double average = weeks == 0 ? 0 : Math.round((double) total / weeks * 100.0) / 100.0;
                    int norm = normFor(teacher);
                    long overload = Math.max(0, Math.round(average) - norm);
                    return new WorkloadItem(
                            teacher.getId(),
                            fullName(teacher),
                            teacher.getDepartment(),
                            total,
                            average,
                            lecture,
                            practice,
                            lab,
                            norm,
                            overload
                    );
                })
                .sorted(Comparator.comparingLong(WorkloadItem::totalPairs).reversed())
                .toList();
    }

    @Transactional
    public WorkloadItem updateWorkloadNorm(UUID teacherId, Integer maxPairsPerWeek) {
        Teacher teacher = teacherRepository.findById(teacherId)
                .orElseThrow(() -> new NotFoundException("Teacher not found"));
        if (maxPairsPerWeek == null || maxPairsPerWeek < 1 || maxPairsPerWeek > 60) {
            throw new IllegalArgumentException("Норма нагрузки должна быть от 1 до 60 пар в неделю");
        }
        teacher.setMaxPairsPerWeek(maxPairsPerWeek);
        teacherRepository.save(teacher);
        return getWorkload().stream().filter(item -> item.teacherId().equals(teacherId)).findFirst().orElseThrow();
    }

    private int normFor(Teacher teacher) {
        if (teacher == null || teacher.getMaxPairsPerWeek() == null || teacher.getMaxPairsPerWeek() <= 0) {
            return WEEKLY_PAIR_LIMIT;
        }
        return teacher.getMaxPairsPerWeek();
    }

    @Transactional(readOnly = true)
    public CurriculumResponse getCurriculum(UUID groupId) {
        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new NotFoundException("Group not found"));
        List<CurriculumItem> items = curriculumRepository.findByGroupIdOrderBySubjectNameAsc(groupId).stream()
                .map(this::toCurriculumItem)
                .toList();
        return new CurriculumResponse(group.getId(), group.getName(), items);
    }

    @Transactional
    public CurriculumItem createCurriculum(CurriculumRequest request) {
        validateCurriculum(request);
        Group group = groupRepository.findById(request.groupId())
                .orElseThrow(() -> new NotFoundException("Group not found"));
        Subject subject = subjectRepository.findById(request.subjectId())
                .orElseThrow(() -> new NotFoundException("Subject not found"));
        if (curriculumRepository.findByGroupIdAndSubjectId(group.getId(), subject.getId()).isPresent()) {
            throw new IllegalArgumentException("Дисциплина уже добавлена в учебный план этой группы");
        }

        CurriculumEntry entry = new CurriculumEntry();
        entry.setGroup(group);
        entry.setSubject(subject);
        applyCurriculum(entry, request);
        return toCurriculumItem(curriculumRepository.save(entry));
    }

    @Transactional
    public CurriculumItem updateCurriculum(UUID id, CurriculumRequest request) {
        validateCurriculum(request);
        CurriculumEntry entry = curriculumRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Curriculum entry not found"));
        Group group = groupRepository.findById(request.groupId())
                .orElseThrow(() -> new NotFoundException("Group not found"));
        Subject subject = subjectRepository.findById(request.subjectId())
                .orElseThrow(() -> new NotFoundException("Subject not found"));
        curriculumRepository.findByGroupIdAndSubjectId(group.getId(), subject.getId())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Дисциплина уже добавлена в учебный план этой группы");
                });

        entry.setGroup(group);
        entry.setSubject(subject);
        applyCurriculum(entry, request);
        return toCurriculumItem(curriculumRepository.save(entry));
    }

    @Transactional
    public void deleteCurriculum(UUID id) {
        if (!curriculumRepository.existsById(id)) {
            throw new NotFoundException("Curriculum entry not found");
        }
        curriculumRepository.deleteById(id);
    }

    private void validateCurriculum(CurriculumRequest request) {
        if (request.groupId() == null || request.subjectId() == null) {
            throw new IllegalArgumentException("Группа и дисциплина обязательны");
        }
        if (request.totalHours() == null || request.lectureHours() == null || request.practiceHours() == null) {
            throw new IllegalArgumentException("Все часы обязательны");
        }
        if (request.totalHours() < 0 || request.lectureHours() < 0 || request.practiceHours() < 0) {
            throw new IllegalArgumentException("Часы не могут быть отрицательными");
        }
        if (request.lectureHours() + request.practiceHours() > request.totalHours()) {
            throw new IllegalArgumentException("Лекции и практики не могут превышать общее количество часов");
        }
    }

    private void applyCurriculum(CurriculumEntry entry, CurriculumRequest request) {
        entry.setTotalHours(request.totalHours());
        entry.setLectureHours(request.lectureHours());
        entry.setPracticeHours(request.practiceHours());
    }

    private CurriculumItem toCurriculumItem(CurriculumEntry entry) {
        List<ScheduleEntry> entries = scheduleEntryRepository
                .findByGroupIdAndSubjectId(entry.getGroup().getId(), entry.getSubject().getId());
        int actualLecture = (int) countType(entries, LessonType.LECTURE) * 2;
        int actualPractice = (int) countType(entries, LessonType.PRACTICE) * 2;
        int actualLab = (int) countType(entries, LessonType.LAB) * 2;
        int actualTotal = actualLecture + actualPractice + actualLab;
        int total = safe(entry.getTotalHours());
        return new CurriculumItem(
                entry.getId(),
                entry.getSubject().getId(),
                entry.getSubject().getName(),
                total,
                safe(entry.getLectureHours()),
                safe(entry.getPracticeHours()),
                actualLecture,
                actualPractice,
                actualTotal,
                Math.max(0, total - actualTotal)
        );
    }

    private long countType(List<ScheduleEntry> entries, LessonType type) {
        return entries.stream().filter(entry -> entry.getLessonType() == type).count();
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private String fullName(Teacher teacher) {
        return String.join(" ",
                teacher.getLastName() == null ? "" : teacher.getLastName(),
                teacher.getFirstName() == null ? "" : teacher.getFirstName(),
                teacher.getMiddleName() == null ? "" : teacher.getMiddleName()).trim();
    }
}
