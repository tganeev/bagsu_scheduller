package com.wol.backend.service;

import com.wol.backend.dto.GeneratorRequest;
import com.wol.backend.dto.GeneratorRequest.GroupRoomBinding;
import com.wol.backend.dto.GeneratorResult;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.TeacherReport;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherReportRepository;
import com.wol.backend.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ReferenceScheduleImportTest {

    private static final String FACULTY = "Факультет государственного управления";
    private static final LocalDate WEEK_START = LocalDate.of(2026, 12, 14);

    @Autowired
    private ReferenceScheduleService referenceScheduleService;
    @Autowired
    private ReferenceScheduleImporter referenceScheduleImporter;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private TeacherRepository teacherRepository;
    @Autowired
    private SubjectRepository subjectRepository;
    @Autowired
    private CurriculumRepository curriculumRepository;
    @Autowired
    private ScheduleEntryRepository scheduleEntryRepository;
    @Autowired
    private ScheduleGeneratorService scheduleGeneratorService;
    @Autowired
    private ScheduleService scheduleService;
    @Autowired
    private TeacherReportRepository teacherReportRepository;

    @BeforeEach
    void importReferenceData() {
        referenceScheduleImporter.importIfNeeded();
    }

    @Test
    void importsReferenceScheduleIntoDirectoriesAndTimetable() {
        assertThat(groupRepository.count()).isGreaterThanOrEqualTo(9);
        assertThat(teacherRepository.count()).isGreaterThanOrEqualTo(27);
        assertThat(subjectRepository.count()).isGreaterThanOrEqualTo(44);
        assertThat(curriculumRepository.count()).isGreaterThan(0);
        assertThat(scheduleEntryRepository.count()).isGreaterThanOrEqualTo(301);
    }

    @Test
    void generatedScheduleReachesReferencePatterns() {
        GeneratorRequest request = new GeneratorRequest(FACULTY, WEEK_START, true, true, true, true);
        request.setEndDate(WEEK_START.plusDays(5));

        GeneratorResult result = scheduleGeneratorService.generate(request);
        assertThat(result.generatedCount()).isGreaterThan(0);

        LocalDate end = WEEK_START.plusDays(5);
        Set<String> referenceGroups = new HashSet<>();
        referenceScheduleService.records().stream()
                .filter(record -> !record.date().isBefore(WEEK_START) && !record.date().isAfter(end))
                .forEach(record -> referenceGroups.add(record.group()));

        List<ScheduleEntry> generated = scheduleEntryRepository.findByDateBetween(WEEK_START, end).stream()
                .filter(entry -> entry.getStatus() == ScheduleStatus.DRAFT)
                .filter(entry -> FACULTY.equals(entry.getGroup().getFaculty()))
                .filter(entry -> referenceGroups.contains(entry.getGroup().getName()))
                .toList();
        assertThat(generated).isNotEmpty();

        Set<String> exact = new HashSet<>();
        Set<String> weekly = new HashSet<>();
        for (ReferenceScheduleService.ReferenceRecord record : referenceScheduleService.records()) {
            if (record.date().isBefore(WEEK_START) || record.date().isAfter(end)) continue;
            exact.add(record.group() + "|" + record.date() + "|" + record.timeSlot() + "|" + record.subject());
            weekly.add(record.group() + "|" + record.subject() + "|"
                    + ReferenceScheduleService.teacherKey(record.teacher()));
        }

        long exactMatches = 0;
        long weeklyMatches = 0;
        for (ScheduleEntry entry : generated) {
            String group = entry.getGroup().getName();
            String date = entry.getDate().toString();
            String slot = String.valueOf(entry.getTimeSlot().getPairNumber());
            String subject = entry.getSubject().getName();
            if (exact.contains(group + "|" + date + "|" + slot + "|" + subject)) exactMatches++;
            if (weekly.contains(group + "|" + subject + "|"
                    + ReferenceScheduleService.teacherKey(entry.getTeacher()))) {
                weeklyMatches++;
            }
        }

        double timeMatch = (double) exactMatches / generated.size();
        double teacherMatch = (double) weeklyMatches / generated.size();
        double similarity = 0.5 * timeMatch + 0.5 * teacherMatch;

        System.out.printf("Reference similarity: time=%.2f, teacher=%.2f, overall=%.2f, generated=%d%n",
                timeMatch, teacherMatch, similarity, generated.size());

        assertThat(similarity).isGreaterThan(0.25);
    }

    @Test
    @Transactional
    void generationUsesOnlyRoomsBoundToGroup() {
        var group = groupRepository.findAll().stream()
                .filter(candidate -> FACULTY.equals(candidate.getFaculty()))
                .filter(candidate -> !curriculumRepository.findByGroupIdOrderBySubjectNameAsc(candidate.getId()).isEmpty())
                .findFirst()
                .orElseThrow();
        Room allowedRoom = roomRepository.findAll().stream()
                .filter(room -> "404".equals(room.getNumber()))
                .findFirst()
                .orElseThrow();

        GeneratorRequest request = new GeneratorRequest(group.getFaculty(), WEEK_START, true, true, true, true);
        request.setEndDate(WEEK_START.plusDays(5));
        request.setGroupIds(List.of(group.getId()));
        request.setGroupRoomBindings(List.of(
                new GroupRoomBinding(List.of(group.getId()), List.of(allowedRoom.getId()))));
        request.setAllowedPairsByStudyForm(Map.of(group.getStudyForm(), List.of(1, 2, 3, 4)));

        GeneratorResult result = scheduleGeneratorService.generate(request);

        assertThat(result.generatedCount()).as("message=%s constraints=%s reasons=%s unplaced=%s", result.message(), result.appliedConstraints(), result.unplacedReasons(), result.unplaced()).isGreaterThan(0);
        assertThat(result.appliedConstraints())
                .anyMatch(constraint -> constraint.contains("Закреплённые аудитории")
                        && constraint.contains("404"));
        List<ScheduleEntry> entries = scheduleEntryRepository.findByVersionId(result.versionId());
        assertThat(entries).isNotEmpty()
                .allMatch(entry -> entry.getRoom() != null
                        && allowedRoom.getId().equals(entry.getRoom().getId()));
    }

    @Test
    void masterViewSupportsFacultyAndCourseFilters() {
        var byCourse = scheduleService.getMasterViewEntries(null, 4, WEEK_START, null, null, null);
        assertThat(byCourse).isNotEmpty();
        assertThat(byCourse).allMatch(entry -> Integer.valueOf(4).equals(entry.group().getCourse()));

        var byFacultyAndCourse = scheduleService.getMasterViewEntries(
                FACULTY, 4, WEEK_START, null, null, null);
        assertThat(byFacultyAndCourse).isNotEmpty();
        assertThat(byFacultyAndCourse).allMatch(entry ->
                FACULTY.equals(entry.group().getFaculty())
                        && Integer.valueOf(4).equals(entry.group().getCourse()));
    }

    @Test
    @Transactional
    void publishSupportsCourseFilter() {
        var result = scheduleService.publish(WEEK_START, null, null, 4);
        assertThat(result).isNotNull();
        assertThat(result.message()).contains("Опубликовано пар:");
    }

    @Test
    @Transactional
    void bulkDeleteRemovesTeacherReportsForDeletedEntries() {
        LocalDate date = LocalDate.of(2026, 11, 30);
        ScheduleEntry entry = scheduleEntryRepository.findByDateBetween(date, date).stream()
                .findFirst()
                .orElseThrow();

        TeacherReport report = new TeacherReport();
        report.setScheduleEntry(entry);
        report.setTeacher(entry.getTeacher());
        report.setDate(entry.getDate());
        report.setConducted(true);
        report.setActualHours(2);
        teacherReportRepository.save(report);

        var result = scheduleService.bulkDelete(date, date, null, List.of(entry.getGroup().getId()));

        assertThat(result.deleted()).isGreaterThan(0);
        assertThat(teacherReportRepository.findById(report.getId())).isEmpty();
    }

    @Test
    @Transactional
    void bulkDeleteRemovesEntriesByGroupsAndFaculty() {
        var group = groupRepository.findByName("ОБГ-41-3").orElseThrow();
        var byGroup = scheduleService.bulkDelete(
                LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 29), null, List.of(group.getId()));
        assertThat(byGroup.deleted()).isGreaterThan(0);

        var byFaculty = scheduleService.bulkDelete(
                LocalDate.of(2026, 12, 29), LocalDate.of(2026, 12, 29), FACULTY, null);
        assertThat(byFaculty.deleted()).isGreaterThan(0);
    }
}
