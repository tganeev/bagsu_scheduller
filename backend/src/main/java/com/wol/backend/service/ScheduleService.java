package com.wol.backend.service;

import com.wol.backend.dto.BulkDeleteResult;
import com.wol.backend.dto.ConflictCheckRequest;
import com.wol.backend.dto.ConflictResponse;
import com.wol.backend.dto.PublishResponse;
import com.wol.backend.dto.ScheduleEntryRequest;
import com.wol.backend.dto.ScheduleEntryResponse;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.exception.ConflictException;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.ScheduleVersionRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TeacherReportRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ScheduleService {

    private final ScheduleEntryRepository scheduleEntryRepository;
    private final ScheduleVersionRepository scheduleVersionRepository;
    private final GroupRepository groupRepository;
    private final SubjectRepository subjectRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final TeacherReportRepository teacherReportRepository;

    public ScheduleService(ScheduleEntryRepository scheduleEntryRepository,
                           ScheduleVersionRepository scheduleVersionRepository,
                           GroupRepository groupRepository,
                           SubjectRepository subjectRepository,
                           TeacherRepository teacherRepository,
                           RoomRepository roomRepository,
                           TimeSlotRepository timeSlotRepository,
                           TeacherReportRepository teacherReportRepository) {
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleVersionRepository = scheduleVersionRepository;
        this.groupRepository = groupRepository;
        this.subjectRepository = subjectRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.teacherReportRepository = teacherReportRepository;
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getEntries(LocalDate date, LocalDate weekStart,
                                                  UUID groupId, ScheduleStatus requestedStatus,
                                                  UUID requestedVersionId) {
        if (groupId == null) {
            throw new IllegalArgumentException("groupId is required");
        }

        LocalDate start;
        LocalDate end;
        if (weekStart != null) {
            start = weekStart;
            end = weekStart.plusDays(5);
        } else if (date != null) {
            start = date;
            end = date;
        } else {
            throw new IllegalArgumentException("date or weekStart is required");
        }

        ScheduleStatus status = isAdmin() ? requestedStatus : ScheduleStatus.PUBLISHED;
        UUID versionId = isAdmin() ? requestedVersionId : resolvePublicVersion(requestedVersionId);

        List<ScheduleEntry> entries;
        if (versionId != null) {
            entries = status != null
                    ? scheduleEntryRepository
                    .findByVersionIdAndDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            versionId, start, end, groupId, status)
                    : scheduleEntryRepository
                    .findByVersionIdAndDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(
                            versionId, start, end, groupId);
        } else if (status != null) {
            entries = scheduleEntryRepository
                    .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(start, end, groupId, status);
        } else {
            entries = scheduleEntryRepository
                    .findByDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(start, end, groupId);
        }

        return entries.stream().map(this::mapToResponse).toList();
    }

    @Transactional
    public ScheduleEntryResponse create(ScheduleEntryRequest request) {
        validateRequest(request);
        assertNoConflict(request.date(), request.timeSlotId(), request.teacherId(), request.roomId(), null,
                request.versionId());

        ScheduleEntry entry = new ScheduleEntry();
        applyRequest(entry, request);
        entry.setStatus(request.status() == null ? ScheduleStatus.DRAFT : request.status());

        return mapToResponse(scheduleEntryRepository.save(entry));
    }

    @Transactional
    public ScheduleEntryResponse update(UUID id, ScheduleEntryRequest request) {
        ScheduleEntry entry = scheduleEntryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Schedule entry not found"));
        validateRequest(request);
        UUID versionId = request.versionId() != null
                ? request.versionId()
                : entry.getVersion() == null ? null : entry.getVersion().getId();
        assertNoConflict(request.date(), request.timeSlotId(), request.teacherId(), request.roomId(), id,
                versionId);

        applyRequest(entry, request);
        if (request.status() != null) {
            entry.setStatus(request.status());
        }

        return mapToResponse(scheduleEntryRepository.save(entry));
    }

    @Transactional
    public void delete(UUID id) {
        if (!scheduleEntryRepository.existsById(id)) {
            throw new NotFoundException("Schedule entry not found");
        }
        teacherReportRepository.deleteByScheduleEntryIdIn(List.of(id));
        scheduleEntryRepository.deleteById(id);
    }

    @Transactional
    public BulkDeleteResult bulkDelete(LocalDate startDate, LocalDate endDate,
                                       String faculty, List<UUID> groupIds) {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Укажите период удаления");
        }
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Дата окончания не может быть раньше даты начала");
        }
        String normalizedFaculty = faculty == null || faculty.isBlank() || "ALL".equalsIgnoreCase(faculty)
                ? null : faculty.trim();
        List<UUID> normalizedGroups = groupIds == null || groupIds.isEmpty() ? null : groupIds;


        List<UUID> entryIds = normalizedGroups == null
                ? scheduleEntryRepository.findIdsByDateRangeAndFaculty(startDate, endDate, normalizedFaculty)
                : scheduleEntryRepository.findIdsByDateRangeFacultyAndGroups(
                        startDate, endDate, normalizedFaculty, normalizedGroups);
        deleteTeacherReports(entryIds);

        int deleted = normalizedGroups == null
                ? scheduleEntryRepository.deleteBulkByFacultyOrAll(startDate, endDate, normalizedFaculty)
                : scheduleEntryRepository.deleteBulkByGroups(startDate, endDate, normalizedFaculty, normalizedGroups);
        return new BulkDeleteResult(deleted, "Удалено пар: " + deleted);
    }

    @Transactional(readOnly = true)
    public ConflictResponse checkConflict(ConflictCheckRequest request) {
        List<String> conflicts = findConflicts(
                request.date(), request.timeSlotId(), request.teacherId(), request.roomId(), request.excludeId(),
                null);
        boolean conflict = !conflicts.isEmpty();
        return new ConflictResponse(conflict, conflicts, conflict ? String.join("; ", conflicts) : "No conflicts");
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getMasterViewEntries(String faculty, Integer course,
                                                            LocalDate weekStart,
                                                            LocalDate startDate, LocalDate endDate,
                                                            ScheduleStatus requestedStatus) {
        return getMasterViewEntries(faculty, null, course, null, weekStart, startDate, endDate, requestedStatus, null);
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getMasterViewEntries(String faculty, Integer course,
                                                            LocalDate weekStart,
                                                            LocalDate startDate, LocalDate endDate,
                                                            ScheduleStatus requestedStatus,
                                                            UUID requestedVersionId) {
        return getMasterViewEntries(faculty, null, course, null, weekStart, startDate, endDate, requestedStatus, requestedVersionId);
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getMasterViewEntries(String faculty, List<String> faculties,
                                                            Integer course, List<Integer> courses,
                                                            LocalDate weekStart,
                                                            LocalDate startDate, LocalDate endDate,
                                                            ScheduleStatus requestedStatus,
                                                            UUID requestedVersionId) {
        return getMasterViewEntries(faculty, faculties, course, courses, null, null, null, null,
                weekStart, startDate, endDate, requestedStatus, requestedVersionId);
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getMasterViewEntries(String faculty, List<String> faculties,
                                                            Integer course, List<Integer> courses,
                                                            String level, List<String> levels,
                                                            String form, List<String> forms,
                                                            LocalDate weekStart,
                                                            LocalDate startDate, LocalDate endDate,
                                                            ScheduleStatus requestedStatus,
                                                            UUID requestedVersionId) {
        List<Group> groups = resolveGroups(faculty, faculties, course, courses, level, levels, form, forms);
        if (groups.isEmpty()) {
            return List.of();
        }
        LocalDate start;
        LocalDate end;
        if (weekStart != null) {
            start = weekStart;
            end = weekStart.plusDays(5);
        } else if (startDate != null && endDate != null) {
            start = startDate;
            end = endDate;
        } else if (startDate != null) {
            start = startDate;
            end = startDate.plusDays(5);
        } else {
            throw new IllegalArgumentException("weekStart or startDate is required");
        }

        ScheduleStatus status = isAdmin() ? requestedStatus : ScheduleStatus.PUBLISHED;
        UUID versionId = isAdmin() ? requestedVersionId : resolvePublicVersion(requestedVersionId);
        List<UUID> groupIds = groups.stream().map(Group::getId).toList();
        return scheduleEntryRepository.findMasterView(groupIds, start, end, status, versionId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private List<Group> resolveGroups(String faculty, Integer course) {
        return resolveGroups(faculty, null, course, null);
    }

    private List<Group> resolveGroups(String faculty, List<String> faculties, Integer course, List<Integer> courses) {
        return resolveGroups(faculty, faculties, course, courses, null, null, null, null);
    }

    private List<Group> resolveGroups(String faculty, List<String> faculties, Integer course, List<Integer> courses,
                                      String level, List<String> levels, String form, List<String> forms) {
        List<String> facultyFilter = normalizeFilter(faculties, faculty);
        List<Integer> courseFilter = normalizeCourses(courses, course);
        List<String> levelFilter = normalizeFilter(levels, level);
        List<String> formFilter = normalizeFilter(forms, form);
        return groupRepository.findAll().stream()
                .filter(group -> facultyFilter.isEmpty() || facultyFilter.stream().anyMatch(v -> equalsName(v, group.getFaculty())))
                .filter(group -> courseFilter.isEmpty() || (group.getCourse() != null && courseFilter.contains(group.getCourse())))
                .filter(group -> levelFilter.isEmpty() || levelFilter.stream().anyMatch(v -> equalsName(v, group.getEducationLevel())))
                .filter(group -> formFilter.isEmpty() || formFilter.stream().anyMatch(v -> equalsName(v, group.getStudyForm())))
                .sorted(java.util.Comparator.comparing(group -> group.getName() == null ? "" : group.getName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<String> normalizeFilter(List<String> values, String single) {
        List<String> result = new java.util.ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    for (String part : value.split(",")) {
                        if (!part.isBlank()) result.add(part.trim());
                    }
                }
            }
        }
        if (result.isEmpty() && single != null && !single.isBlank()) {
            for (String part : single.split(",")) {
                if (!part.isBlank()) result.add(part.trim());
            }
        }
        return result;
    }

    private List<Integer> normalizeCourses(List<Integer> values, Integer single) {
        List<Integer> result = new java.util.ArrayList<>();
        if (values != null) {
            for (Integer value : values) {
                if (value != null) result.add(value);
            }
        }
        if (result.isEmpty() && single != null) result.add(single);
        return result;
    }

    private boolean equalsName(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    @Transactional
    public PublishResponse publish(LocalDate weekStart, UUID groupId, String faculty, Integer course) {
        if (weekStart == null) {
            throw new IllegalArgumentException("weekStart is required");
        }
        boolean hasFaculty = faculty != null && !faculty.isBlank();
        boolean hasCourse = course != null;
        if ((groupId == null && !hasFaculty && !hasCourse)
                || (groupId != null && (hasFaculty || hasCourse))) {
            throw new IllegalArgumentException("groupId, faculty or course is required");
        }

        LocalDate start = weekStart.with(DayOfWeek.MONDAY);
        LocalDate end = start.plusDays(5);
        List<ScheduleEntry> entries;
        if (hasFaculty || hasCourse) {
            List<Group> groups = resolveGroups(faculty, course);
            if (groups.isEmpty()) {
                return new PublishResponse(0, "Опубликовано пар: 0");
            }
            List<UUID> groupIds = groups.stream().map(Group::getId).toList();
            entries = scheduleEntryRepository.findMasterView(groupIds, start, end, ScheduleStatus.DRAFT, null);
            deleteTeacherReports(scheduleEntryRepository.findIdsByDateRangeStatusAndGroups(
                    start, end, ScheduleStatus.PUBLISHED, groupIds));
            scheduleEntryRepository.deleteByDateRangeStatusAndGroupIds(
                    start, end, ScheduleStatus.PUBLISHED, groupIds);
        } else {
            entries = scheduleEntryRepository
                    .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            start, end, groupId, ScheduleStatus.DRAFT);
            List<ScheduleEntry> published = scheduleEntryRepository
                    .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            start, end, groupId, ScheduleStatus.PUBLISHED);
            deleteTeacherReports(published.stream().map(ScheduleEntry::getId).toList());
            scheduleEntryRepository.deleteAllById(published.stream().map(ScheduleEntry::getId).toList());
        }

        entries.forEach(entry -> entry.setStatus(ScheduleStatus.PUBLISHED));
        scheduleEntryRepository.saveAll(entries);

        return new PublishResponse(entries.size(), "Опубликовано пар: " + entries.size());
    }

    @Transactional(readOnly = true)
    public List<ScheduleVersion> getVersions() {
        return scheduleVersionRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public PublishResponse publishVersion(UUID versionId) {
        ScheduleVersion version = findVersion(versionId);
        scheduleEntryRepository.markOtherVersionsDraft(versionId);
        scheduleVersionRepository.deactivateOthers(versionId);
        int published = scheduleEntryRepository.updateStatusByVersionId(versionId, ScheduleStatus.PUBLISHED);
        version.setStatus(ScheduleStatus.PUBLISHED);
        version.setIsActive(true);
        scheduleVersionRepository.save(version);
        return new PublishResponse(published, "Версия «" + version.getName() + "» опубликована. Пар: " + published);
    }

    private void deleteTeacherReports(List<UUID> scheduleEntryIds) {
        if (!scheduleEntryIds.isEmpty()) {
            teacherReportRepository.deleteByScheduleEntryIdIn(scheduleEntryIds);
        }
    }

    private void validateRequest(ScheduleEntryRequest request) {
        if (request.date() == null || request.timeSlotId() == null || request.groupId() == null
                || request.subjectId() == null || request.teacherId() == null || request.roomId() == null
                || request.lessonType() == null) {
            throw new IllegalArgumentException("Все поля занятия обязательны");
        }
    }

    private void applyRequest(ScheduleEntry entry, ScheduleEntryRequest request) {
        entry.setDate(request.date());
        entry.setTimeSlot(findTimeSlot(request.timeSlotId()));
        entry.setGroup(findGroup(request.groupId()));
        entry.setSubject(findSubject(request.subjectId()));
        entry.setTeacher(findTeacher(request.teacherId()));
        entry.setRoom(findRoom(request.roomId()));
        entry.setLessonType(request.lessonType());
        if (request.versionId() != null) {
            entry.setVersion(findVersion(request.versionId()));
        }
    }

    private void assertNoConflict(LocalDate date, UUID timeSlotId, UUID teacherId, UUID roomId, UUID excludeId,
                                  UUID versionId) {
        List<String> conflicts = findConflicts(date, timeSlotId, teacherId, roomId, excludeId, versionId);
        if (!conflicts.isEmpty()) {
            throw new ConflictException(String.join("; ", conflicts), conflicts);
        }
    }

    private List<String> findConflicts(LocalDate date, UUID timeSlotId, UUID teacherId, UUID roomId, UUID excludeId,
                                       UUID versionId) {
        if (date == null || timeSlotId == null) {
            throw new IllegalArgumentException("date and timeSlotId are required");
        }

        List<String> conflicts = new ArrayList<>();
        List<ScheduleEntry> entries = scheduleEntryRepository.findByDateAndTimeSlotId(date, timeSlotId);

        for (ScheduleEntry entry : entries) {
            if (excludeId != null && excludeId.equals(entry.getId())) {
                continue;
            }
            UUID entryVersionId = entry.getVersion() == null ? null : entry.getVersion().getId();
            if (versionId != null && !versionId.equals(entryVersionId)) {
                continue;
            }
            if (versionId == null && entryVersionId != null) {
                continue;
            }
            if (teacherId != null && entry.getTeacher() != null && teacherId.equals(entry.getTeacher().getId())) {
                conflicts.add("Преподаватель уже занят в это время");
            }
            if (roomId != null && entry.getRoom() != null && roomId.equals(entry.getRoom().getId())) {
                conflicts.add("Аудитория уже занята в это время");
            }
        }

        return conflicts.stream().distinct().toList();
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private ScheduleEntryResponse mapToResponse(ScheduleEntry entry) {
        return new ScheduleEntryResponse(
                entry.getId(),
                entry.getDate(),
                entry.getTimeSlot(),
                entry.getGroup(),
                entry.getSubject(),
                entry.getTeacher(),
                entry.getRoom(),
                entry.getLessonType(),
                entry.getStatus(),
                entry.getVersion() == null ? null : entry.getVersion().getId()
        );
    }

    private UUID resolvePublicVersion(UUID requestedVersionId) {
        if (requestedVersionId != null) {
            return requestedVersionId;
        }
        return scheduleVersionRepository.findFirstByIsActiveTrueOrderByCreatedAtDesc()
                .map(ScheduleVersion::getId)
                .orElse(null);
    }

    private ScheduleVersion findVersion(UUID id) {
        return scheduleVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Schedule version not found: " + id));
    }

    private Group findGroup(UUID id) {
        return groupRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Group not found: " + id));
    }

    private Subject findSubject(UUID id) {
        return subjectRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Subject not found: " + id));
    }

    private Teacher findTeacher(UUID id) {
        return teacherRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Teacher not found: " + id));
    }

    private Room findRoom(UUID id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Room not found: " + id));
    }

    private TimeSlot findTimeSlot(UUID id) {
        return timeSlotRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Time slot not found: " + id));
    }
}
