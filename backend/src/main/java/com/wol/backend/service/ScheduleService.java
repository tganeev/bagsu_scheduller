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
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.exception.ConflictException;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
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
    private final GroupRepository groupRepository;
    private final SubjectRepository subjectRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;

    public ScheduleService(ScheduleEntryRepository scheduleEntryRepository,
                           GroupRepository groupRepository,
                           SubjectRepository subjectRepository,
                           TeacherRepository teacherRepository,
                           RoomRepository roomRepository,
                           TimeSlotRepository timeSlotRepository) {
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.groupRepository = groupRepository;
        this.subjectRepository = subjectRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getEntries(LocalDate date, LocalDate weekStart,
                                                  UUID groupId, ScheduleStatus requestedStatus) {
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

        List<ScheduleEntry> entries;
        if (status != null) {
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
        assertNoConflict(request.date(), request.timeSlotId(), request.teacherId(), request.roomId(), null);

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
        assertNoConflict(request.date(), request.timeSlotId(), request.teacherId(), request.roomId(), id);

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


        int deleted = normalizedGroups == null
                ? scheduleEntryRepository.deleteBulkByFacultyOrAll(startDate, endDate, normalizedFaculty)
                : scheduleEntryRepository.deleteBulkByGroups(startDate, endDate, normalizedFaculty, normalizedGroups);
        return new BulkDeleteResult(deleted, "Удалено пар: " + deleted);
    }

    @Transactional(readOnly = true)
    public ConflictResponse checkConflict(ConflictCheckRequest request) {
        List<String> conflicts = findConflicts(
                request.date(), request.timeSlotId(), request.teacherId(), request.roomId(), request.excludeId());
        boolean conflict = !conflicts.isEmpty();
        return new ConflictResponse(conflict, conflicts, conflict ? String.join("; ", conflicts) : "No conflicts");
    }

    @Transactional(readOnly = true)
    public List<ScheduleEntryResponse> getMasterViewEntries(String faculty, Integer course,
                                                            LocalDate weekStart,
                                                            LocalDate startDate, LocalDate endDate,
                                                            ScheduleStatus requestedStatus) {
        List<Group> groups = resolveGroups(faculty, course);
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
        List<UUID> groupIds = groups.stream().map(Group::getId).toList();
        return scheduleEntryRepository.findMasterView(groupIds, start, end, status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private List<Group> resolveGroups(String faculty, Integer course) {
        boolean hasFaculty = faculty != null && !faculty.isBlank();
        if (!hasFaculty && course == null) {
            throw new IllegalArgumentException("faculty or course is required");
        }
        if (hasFaculty && course != null) {
            return groupRepository.findByFacultyAndCourseOrderByNameAsc(faculty.trim(), course);
        }
        if (hasFaculty) {
            return groupRepository.findByFacultyOrderByNameAsc(faculty.trim());
        }
        return groupRepository.findByCourseOrderByNameAsc(course);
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
            entries = scheduleEntryRepository.findMasterView(groupIds, start, end, ScheduleStatus.DRAFT);
            scheduleEntryRepository.deleteByDateRangeStatusAndGroupIds(
                    start, end, ScheduleStatus.PUBLISHED, groupIds);
        } else {
            entries = scheduleEntryRepository
                    .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            start, end, groupId, ScheduleStatus.DRAFT);
            List<ScheduleEntry> published = scheduleEntryRepository
                    .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            start, end, groupId, ScheduleStatus.PUBLISHED);
            scheduleEntryRepository.deleteAll(published);
        }

        entries.forEach(entry -> entry.setStatus(ScheduleStatus.PUBLISHED));
        scheduleEntryRepository.saveAll(entries);

        return new PublishResponse(entries.size(), "Опубликовано пар: " + entries.size());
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
    }

    private void assertNoConflict(LocalDate date, UUID timeSlotId, UUID teacherId, UUID roomId, UUID excludeId) {
        List<String> conflicts = findConflicts(date, timeSlotId, teacherId, roomId, excludeId);
        if (!conflicts.isEmpty()) {
            throw new ConflictException(String.join("; ", conflicts), conflicts);
        }
    }

    private List<String> findConflicts(LocalDate date, UUID timeSlotId, UUID teacherId, UUID roomId, UUID excludeId) {
        if (date == null || timeSlotId == null) {
            throw new IllegalArgumentException("date and timeSlotId are required");
        }

        List<String> conflicts = new ArrayList<>();
        List<ScheduleEntry> entries = scheduleEntryRepository.findByDateAndTimeSlotId(date, timeSlotId);

        for (ScheduleEntry entry : entries) {
            if (excludeId != null && excludeId.equals(entry.getId())) {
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
                entry.getStatus()
        );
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
