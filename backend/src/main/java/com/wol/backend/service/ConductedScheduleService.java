package com.wol.backend.service;

import com.wol.backend.dto.conducted.ConductedLessonResponse;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TeacherReport;
import com.wol.backend.entity.TeacherReportStatus;
import com.wol.backend.entity.User;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TeacherReportRepository;
import com.wol.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ConductedScheduleService {

    private final ScheduleEntryRepository scheduleEntryRepository;
    private final TeacherReportRepository teacherReportRepository;
    private final UserRepository userRepository;
    private final RbacService rbacService;

    public ConductedScheduleService(ScheduleEntryRepository scheduleEntryRepository,
                                    TeacherReportRepository teacherReportRepository,
                                    UserRepository userRepository,
                                    RbacService rbacService) {
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.teacherReportRepository = teacherReportRepository;
        this.userRepository = userRepository;
        this.rbacService = rbacService;
    }

    @Transactional
    public List<ConductedLessonResponse> teacherWeek(String email, LocalDate requestedWeekStart) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        Teacher teacher = user.getTeacher();
        if (teacher == null) {
            rbacService.assignTeacherIfPossible(user);
            teacher = user.getTeacher();
            if (teacher != null) {
                userRepository.save(user);
            }
        }
        if (teacher == null) {
            throw new IllegalArgumentException("Учётная запись не привязана к преподавателю");
        }
        LocalDate start = weekStart(requestedWeekStart);
        List<ScheduleEntry> entries = scheduleEntryRepository
                .findByDateBetweenAndTeacherIdOrderByDateAscTimeSlotPairNumberAsc(
                        start, start.plusDays(6), teacher.getId());
        Map<UUID, TeacherReport> reports = reportsFor(entries);
        UUID teacherId = teacher.getId();
        return entries.stream()
                .filter(entry -> entry.getTeacher() != null && teacherId.equals(entry.getTeacher().getId()))
                .map(entry -> toResponse(entry, reports.get(entry.getId())))
                .toList();
    }

    @Transactional
    public ConductedLessonResponse updateTeacherStatus(String email, UUID entryId, String status) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        Teacher teacher = user.getTeacher();
        if (teacher == null) {
            rbacService.assignTeacherIfPossible(user);
            teacher = user.getTeacher();
        }
        if (teacher == null) {
            throw new IllegalArgumentException("Учётная запись не привязана к преподавателю");
        }
        ScheduleEntry entry = findEntry(entryId);
        if (entry.getTeacher() == null || !teacher.getId().equals(entry.getTeacher().getId())) {
            throw new IllegalArgumentException("Занятие не принадлежит преподавателю");
        }
        return update(entry, status);
    }

    @Transactional(readOnly = true)
    public List<ConductedLessonResponse> adminWeek(LocalDate requestedWeekStart) {
        LocalDate start = weekStart(requestedWeekStart);
        List<ScheduleEntry> entries = scheduleEntryRepository
                .findByDateBetweenOrderByDateAscTimeSlotPairNumberAsc(start, start.plusDays(6));
        Map<UUID, TeacherReport> reports = reportsFor(entries);
        return entries.stream()
                .map(entry -> toResponse(entry, reports.get(entry.getId())))
                .toList();
    }

    @Transactional
    public ConductedLessonResponse updateAdminStatus(UUID entryId, String status) {
        return update(findEntry(entryId), status);
    }

    private ConductedLessonResponse update(ScheduleEntry entry, String rawStatus) {
        TeacherReportStatus status = parseStatus(rawStatus);
        TeacherReport report = teacherReportRepository.findFirstByScheduleEntryId(entry.getId())
                .orElseGet(TeacherReport::new);
        report.setScheduleEntry(entry);
        report.setTeacher(entry.getTeacher());
        report.setDate(entry.getDate());
        report.setStatus(status);
        report.setActualHours(status == TeacherReportStatus.CONDUCTED ? hours(entry) : 0);
        return toResponse(entry, teacherReportRepository.save(report));
    }

    private Map<UUID, TeacherReport> reportsFor(List<ScheduleEntry> entries) {
        List<UUID> ids = entries.stream()
                .map(ScheduleEntry::getId)
                .filter(id -> id != null)
                .toList();
        Map<UUID, TeacherReport> result = new HashMap<>();
        if (ids.isEmpty()) return result;
        for (TeacherReport report : teacherReportRepository.findByScheduleEntryIdIn(ids)) {
            if (report.getScheduleEntry() == null || report.getScheduleEntry().getId() == null) continue;
            result.merge(report.getScheduleEntry().getId(), report, (left, right) -> {
                if (left.getUpdatedAt() == null) return right;
                if (right.getUpdatedAt() == null) return left;
                return left.getUpdatedAt().isAfter(right.getUpdatedAt()) ? left : right;
            });
        }
        return result;
    }

    private ConductedLessonResponse toResponse(ScheduleEntry entry, TeacherReport report) {
        return new ConductedLessonResponse(
                entry.getId(),
                report == null ? null : report.getId(),
                entry.getDate(),
                entry.getTimeSlot() == null ? null : entry.getTimeSlot().getPairNumber(),
                entry.getTimeSlot() == null || entry.getTimeSlot().getStartTime() == null
                        ? null : entry.getTimeSlot().getStartTime().toString(),
                entry.getTimeSlot() == null || entry.getTimeSlot().getEndTime() == null
                        ? null : entry.getTimeSlot().getEndTime().toString(),
                entry.getGroup() == null ? null : entry.getGroup().getName(),
                entry.getSubject() == null ? null : entry.getSubject().getName(),
                entry.getRoom() == null ? null : entry.getRoom().getNumber(),
                teacherName(entry.getTeacher()),
                entry.getLessonType() == null ? null : entry.getLessonType().name(),
                statusOf(report)
        );
    }

    private String statusOf(TeacherReport report) {
        if (report == null) return TeacherReportStatus.NOT_CONDUCTED.name();
        if (report.getStatus() != null) return report.getStatus().name();
        return Boolean.TRUE.equals(report.getConducted())
                ? TeacherReportStatus.CONDUCTED.name()
                : TeacherReportStatus.NOT_CONDUCTED.name();
    }

    private TeacherReportStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException("Укажите статус занятия");
        }
        try {
            return TeacherReportStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Неизвестный статус занятия: " + status);
        }
    }

    private ScheduleEntry findEntry(UUID entryId) {
        return scheduleEntryRepository.findById(entryId)
                .orElseThrow(() -> new NotFoundException("Занятие не найдено"));
    }

    private LocalDate weekStart(LocalDate value) {
        LocalDate base = value == null ? LocalDate.now() : value;
        return base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private int hours(ScheduleEntry entry) {
        if (entry.getTimeSlot() == null
                || entry.getTimeSlot().getStartTime() == null
                || entry.getTimeSlot().getEndTime() == null) {
            return 2;
        }
        long minutes = Duration.between(
                entry.getTimeSlot().getStartTime(),
                entry.getTimeSlot().getEndTime()).toMinutes();
        if (minutes <= 0) return 2;
        return Math.max(1, (int) Math.round(minutes / 45.0));
    }

    private String teacherName(Teacher teacher) {
        if (teacher == null) return null;
        StringBuilder builder = new StringBuilder();
        if (teacher.getLastName() != null) builder.append(teacher.getLastName());
        if (teacher.getFirstName() != null) {
            if (!builder.isEmpty()) builder.append(' ');
            builder.append(teacher.getFirstName());
        }
        if (teacher.getMiddleName() != null && !teacher.getMiddleName().isBlank()) {
            if (!builder.isEmpty()) builder.append(' ');
            builder.append(teacher.getMiddleName());
        }
        return builder.toString();
    }
}
