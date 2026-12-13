package com.wol.backend.service;

import com.wol.backend.dto.bot.BotDayScheduleResponse;
import com.wol.backend.dto.bot.BotGroupResponse;
import com.wol.backend.dto.bot.BotLessonResponse;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.entity.Teacher;
import com.wol.backend.exception.ForbiddenException;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.ScheduleVersionRepository;
import com.wol.backend.repository.TeacherRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class BotApiService {

    private final GroupRepository groupRepository;
    private final TeacherRepository teacherRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final ScheduleVersionRepository scheduleVersionRepository;
    private final PublicScheduleSettingsService settingsService;
    private final BotTextFormatter textFormatter;

    public BotApiService(GroupRepository groupRepository,
                         TeacherRepository teacherRepository,
                         ScheduleEntryRepository scheduleEntryRepository,
                         ScheduleVersionRepository scheduleVersionRepository,
                         PublicScheduleSettingsService settingsService,
                         BotTextFormatter textFormatter) {
        this.groupRepository = groupRepository;
        this.teacherRepository = teacherRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleVersionRepository = scheduleVersionRepository;
        this.settingsService = settingsService;
        this.textFormatter = textFormatter;
    }

    public void assertEnabled() {
        Boolean enabled = settingsService.get().botApiEnabled();
        if (!Boolean.TRUE.equals(enabled)) {
            throw new ForbiddenException("Bot API отключён в настройках системы");
        }
    }

    @Cacheable(cacheNames = "botGroups")
    @Transactional(readOnly = true)
    public List<BotGroupResponse> groups() {
        return groupRepository.findAllByOrderByNameAsc().stream()
                .map(group -> new BotGroupResponse(
                        group.getId().toString(),
                        safe(group.getName(), "Без названия"),
                        group.getCourse(),
                        safe(group.getStudyForm(), "")))
                .toList();
    }

    @Cacheable(cacheNames = "botScheduleDay", key = "#groupId + ':' + #date")
    @Transactional(readOnly = true)
    public BotDayScheduleResponse day(UUID groupId, LocalDate date) {
        Group group = findGroup(groupId);
        List<ScheduleEntry> entries = entriesForGroup(groupId, date, date);
        return dayResponse(date, safe(group.getName(), "Группа"), null, entries, false);
    }

    @Cacheable(cacheNames = "botScheduleWeek", key = "#groupId + ':' + #startDate")
    @Transactional(readOnly = true)
    public List<BotDayScheduleResponse> week(UUID groupId, LocalDate startDate) {
        Group group = findGroup(groupId);
        LocalDate start = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate end = start.plusDays(6);
        List<ScheduleEntry> entries = entriesForGroup(groupId, start, end);
        Map<LocalDate, List<ScheduleEntry>> byDate = byDate(entries);
        List<BotDayScheduleResponse> days = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            days.add(dayResponse(date, safe(group.getName(), "Группа"), null, byDate.getOrDefault(date, List.of()), false));
        }
        return List.copyOf(days);
    }

    @Cacheable(cacheNames = "botTeacherDay", key = "#teacherId + ':' + #date")
    @Transactional(readOnly = true)
    public BotDayScheduleResponse teacherDay(UUID teacherId, LocalDate date) {
        Teacher teacher = teacherRepository.findById(teacherId)
                .orElseThrow(() -> new NotFoundException("Преподаватель не найден"));
        UUID activeVersionId = activeVersionId();
        List<ScheduleEntry> entries = scheduleEntryRepository
                .findByDateBetweenAndTeacherIdOrderByDateAscTimeSlotPairNumberAsc(date, date, teacherId)
                .stream()
                .filter(entry -> entry.getStatus() == ScheduleStatus.PUBLISHED)
                .filter(entry -> activeVersionId == null
                        || (entry.getVersion() != null && activeVersionId.equals(entry.getVersion().getId())))
                .toList();
        return dayResponse(date, null, teacherName(teacher), entries, true);
    }

    private Group findGroup(UUID groupId) {
        if (groupId == null) {
            throw new IllegalArgumentException("Не указан groupId");
        }
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new NotFoundException("Группа не найдена"));
    }

    private List<ScheduleEntry> entriesForGroup(UUID groupId, LocalDate start, LocalDate end) {
        UUID activeVersionId = activeVersionId();
        if (activeVersionId != null) {
            return scheduleEntryRepository
                    .findByVersionIdAndDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            activeVersionId, start, end, groupId, ScheduleStatus.PUBLISHED);
        }
        return scheduleEntryRepository
                .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                        start, end, groupId, ScheduleStatus.PUBLISHED);
    }

    private UUID activeVersionId() {
        return scheduleVersionRepository.findFirstByIsActiveTrueOrderByCreatedAtDesc()
                .map(ScheduleVersion::getId)
                .orElse(null);
    }

    private Map<LocalDate, List<ScheduleEntry>> byDate(List<ScheduleEntry> entries) {
        Map<LocalDate, List<ScheduleEntry>> result = new LinkedHashMap<>();
        for (ScheduleEntry entry : entries) {
            if (entry.getDate() == null) continue;
            result.computeIfAbsent(entry.getDate(), key -> new ArrayList<>()).add(entry);
        }
        return result;
    }

    private BotDayScheduleResponse dayResponse(LocalDate date,
                                               String group,
                                               String teacher,
                                               List<ScheduleEntry> entries,
                                               boolean teacherView) {
        List<BotLessonResponse> lessons = entries.stream()
                .sorted(Comparator
                        .comparing((ScheduleEntry entry) -> entry.getTimeSlot() == null
                                ? 0 : entry.getTimeSlot().getPairNumber(), Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(entry -> safe(entry.getSubject() == null ? null : entry.getSubject().getName(), "")))
                .map(entry -> lesson(entry, teacherView))
                .toList();
        return new BotDayScheduleResponse(
                date,
                dayOfWeek(date.getDayOfWeek()),
                group,
                teacher,
                lessons);
    }

    private BotLessonResponse lesson(ScheduleEntry entry, boolean teacherView) {
        String time = entry.getTimeSlot() == null
                ? "—"
                : textFormatter.formatTime(entry.getTimeSlot().getStartTime(), entry.getTimeSlot().getEndTime());
        return new BotLessonResponse(
                entry.getTimeSlot() == null || entry.getTimeSlot().getPairNumber() == null
                        ? 0 : entry.getTimeSlot().getPairNumber(),
                time,
                safe(entry.getSubject() == null ? null : entry.getSubject().getName(), "—"),
                teacherName(entry.getTeacher()),
                safe(entry.getRoom() == null ? null : entry.getRoom().getNumber(), "—"),
                lessonType(entry.getLessonType()),
                teacherView && entry.getGroup() != null ? safe(entry.getGroup().getName(), null) : null);
    }

    private String teacherName(Teacher teacher) {
        if (teacher == null) return "—";
        String last = safe(teacher.getLastName(), "").trim();
        String first = safe(teacher.getFirstName(), "").trim();
        String middle = safe(teacher.getMiddleName(), "").trim();
        String initials = "";
        if (!first.isEmpty()) {
            initials += first.substring(0, 1).toUpperCase(Locale.ROOT) + ".";
        }
        if (!middle.isEmpty()) {
            initials += middle.substring(0, 1).toUpperCase(Locale.ROOT) + ".";
        }
        String result = (last + " " + initials).trim();
        return result.isEmpty() ? "—" : result;
    }

    private String lessonType(LessonType type) {
        if (type == null) return "—";
        return switch (type) {
            case LECTURE -> "ЛК";
            case PRACTICE -> "ПЗ";
            case LAB -> "ЛБ";
        };
    }

    private String dayOfWeek(DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "Понедельник";
            case TUESDAY -> "Вторник";
            case WEDNESDAY -> "Среда";
            case THURSDAY -> "Четверг";
            case FRIDAY -> "Пятница";
            case SATURDAY -> "Суббота";
            case SUNDAY -> "Воскресенье";
        };
    }

    private String safe(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
