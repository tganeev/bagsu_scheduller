package com.wol.backend.service;

import com.wol.backend.dto.graph.ScheduleGraphEdge;
import com.wol.backend.dto.graph.ScheduleGraphNode;
import com.wol.backend.dto.graph.ScheduleGraphResponse;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TeacherReport;
import com.wol.backend.entity.TeacherReportStatus;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.ScheduleVersionRepository;
import com.wol.backend.repository.TeacherReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ScheduleGraphService {

    private final ScheduleEntryRepository scheduleEntryRepository;
    private final ScheduleVersionRepository scheduleVersionRepository;
    private final TeacherReportRepository teacherReportRepository;

    public ScheduleGraphService(ScheduleEntryRepository scheduleEntryRepository,
                                ScheduleVersionRepository scheduleVersionRepository,
                                TeacherReportRepository teacherReportRepository) {
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleVersionRepository = scheduleVersionRepository;
        this.teacherReportRepository = teacherReportRepository;
    }

    @Transactional(readOnly = true)
    public ScheduleGraphResponse build(UUID versionId) {
        ScheduleVersion version = resolveVersion(versionId);
        if (version == null) {
            return new ScheduleGraphResponse(null, null, null, List.of(), List.of());
        }

        List<ScheduleEntry> entries = scheduleEntryRepository.findGraphByVersionId(version.getId());
        Map<UUID, TeacherReport> reports = new HashMap<>();
        if (!entries.isEmpty()) {
            teacherReportRepository.findByScheduleEntryIdIn(entries.stream().map(ScheduleEntry::getId).toList())
                    .forEach(report -> {
                        if (report.getScheduleEntry() != null) {
                            reports.put(report.getScheduleEntry().getId(), report);
                        }
                    });
        }

        Map<UUID, LinkedHashSet<String>> conflicts = new HashMap<>();
        Map<String, ScheduleGraphEdge> edges = new LinkedHashMap<>();
        Map<String, List<ScheduleEntry>> buckets = new LinkedHashMap<>();
        for (ScheduleEntry entry : entries) {
            buckets.computeIfAbsent(bucketKey(entry), key -> new ArrayList<>()).add(entry);
        }

        for (List<ScheduleEntry> bucket : buckets.values()) {
            for (int i = 0; i < bucket.size(); i++) {
                for (int j = i + 1; j < bucket.size(); j++) {
                    ScheduleEntry left = bucket.get(i);
                    ScheduleEntry right = bucket.get(j);
                    List<String> reasonsForLeft = conflictReasons(left, right);
                    List<String> reasonsForRight = conflictReasons(right, left);
                    if (reasonsForLeft.isEmpty() && reasonsForRight.isEmpty()) continue;

                    conflicts.computeIfAbsent(left.getId(), id -> new LinkedHashSet<>()).addAll(reasonsForLeft);
                    conflicts.computeIfAbsent(right.getId(), id -> new LinkedHashSet<>()).addAll(reasonsForRight);

                    String first = left.getId().toString();
                    String second = right.getId().toString();
                    String from = first.compareTo(second) <= 0 ? first : second;
                    String to = first.compareTo(second) <= 0 ? second : first;
                    String pairKey = from + "|" + to;
                    List<String> edgeReasons = conflictSummary(left, right);
                    ScheduleGraphEdge existing = edges.get(pairKey);
                    if (existing == null) {
                        edges.put(pairKey, new ScheduleGraphEdge(
                                pairKey,
                                from,
                                to,
                                "HARD",
                                String.join("; ", edgeReasons)
                        ));
                    } else {
                        Set<String> merged = new LinkedHashSet<>(List.of(existing.label().split("; ")));
                        merged.addAll(edgeReasons);
                        edges.put(pairKey, new ScheduleGraphEdge(
                                existing.id(),
                                existing.from(),
                                existing.to(),
                                existing.type(),
                                String.join("; ", merged)
                        ));
                    }
                }
            }
        }

        List<ScheduleGraphNode> nodes = entries.stream()
                .map(entry -> toNode(entry, reports.get(entry.getId()), conflicts.get(entry.getId())))
                .toList();

        return new ScheduleGraphResponse(
                version.getId(),
                version.getName(),
                version.getStatus() == null ? null : version.getStatus().name(),
                nodes,
                new ArrayList<>(edges.values())
        );
    }

    private ScheduleVersion resolveVersion(UUID requestedVersionId) {
        if (requestedVersionId != null) {
            return scheduleVersionRepository.findById(requestedVersionId)
                    .orElseThrow(() -> new NotFoundException("Schedule version not found: " + requestedVersionId));
        }
        return scheduleVersionRepository.findFirstByIsActiveTrueOrderByCreatedAtDesc()
                .or(() -> scheduleVersionRepository.findFirstByOrderByCreatedAtDesc())
                .orElse(null);
    }

    private List<String> conflictReasons(ScheduleEntry entry, ScheduleEntry other) {
        List<String> reasons = new ArrayList<>();
        if (same(entry.getTeacher(), other.getTeacher())) {
            reasons.add("Преподаватель " + teacherName(entry.getTeacher()) + " уже занят: " + entryRef(other));
        }
        if (same(entry.getRoom(), other.getRoom())) {
            reasons.add("Аудитория " + roomName(entry.getRoom()) + " уже занята: " + entryRef(other));
        }
        if (same(entry.getGroup(), other.getGroup())) {
            reasons.add("Группа " + groupName(entry.getGroup()) + " уже занята: " + entryRef(other));
        }
        return reasons;
    }

    private List<String> conflictSummary(ScheduleEntry left, ScheduleEntry right) {
        List<String> reasons = new ArrayList<>();
        if (same(left.getTeacher(), right.getTeacher())) {
            reasons.add("Преподаватель: " + teacherName(left.getTeacher()));
        }
        if (same(left.getRoom(), right.getRoom())) {
            reasons.add("Аудитория: " + roomName(left.getRoom()));
        }
        if (same(left.getGroup(), right.getGroup())) {
            reasons.add("Группа: " + groupName(left.getGroup()));
        }
        return reasons;
    }

    private String entryRef(ScheduleEntry entry) {
        String group = groupName(entry.getGroup());
        String subject = entry.getSubject() == null || entry.getSubject().getName() == null ? "Дисциплина" : entry.getSubject().getName();
        String room = roomName(entry.getRoom());
        String teacher = teacherName(entry.getTeacher());
        return group + " / " + subject
                + (teacher.isBlank() ? "" : " / " + teacher)
                + " / " + room;
    }

    private ScheduleGraphNode toNode(ScheduleEntry entry, TeacherReport report, Set<String> conflicts) {
        List<String> reasons = conflicts == null ? List.of() : new ArrayList<>(conflicts);
        boolean conducted = report != null
                && (report.getStatus() == TeacherReportStatus.CONDUCTED || Boolean.TRUE.equals(report.getConducted()));
        String status;
        if (!reasons.isEmpty()) {
            status = "CONFLICT";
        } else if (conducted) {
            status = "CONDUCTED";
        } else if (entry.getStatus() == ScheduleStatus.PUBLISHED) {
            status = "PUBLISHED";
        } else {
            status = "DRAFT";
        }

        String groupName = groupName(entry.getGroup());
        String subjectName = entry.getSubject() == null || entry.getSubject().getName() == null
                ? "Дисциплина"
                : entry.getSubject().getName();
        String teacherName = teacherName(entry.getTeacher());
        String time = entry.getTimeSlot() == null
                ? ""
                : entry.getTimeSlot().getStartTime() + "–" + entry.getTimeSlot().getEndTime();
        String label = groupName + " · " + subjectName
                + (teacherName.isBlank() ? "" : " (" + teacherName + ")");

        return new ScheduleGraphNode(
                entry.getId(),
                label,
                status,
                entry.getGroup() == null ? null : entry.getGroup().getId(),
                entry.getTeacher() == null ? null : entry.getTeacher().getId(),
                groupName,
                subjectName,
                teacherName,
                roomName(entry.getRoom()),
                entry.getDate(),
                entry.getTimeSlot() == null ? null : entry.getTimeSlot().getPairNumber(),
                time,
                entry.getLessonType() == null ? null : entry.getLessonType().name(),
                conducted,
                reasons
        );
    }

    private String bucketKey(ScheduleEntry entry) {
        LocalDate date = entry.getDate();
        UUID slotId = entry.getTimeSlot() == null ? null : entry.getTimeSlot().getId();
        return String.valueOf(date) + "|" + String.valueOf(slotId);
    }

    private boolean same(Object left, Object right) {
        if (left == null || right == null) return false;
        if (left instanceof Group l && right instanceof Group r) return l.getId() != null && l.getId().equals(r.getId());
        if (left instanceof Teacher l && right instanceof Teacher r) return l.getId() != null && l.getId().equals(r.getId());
        if (left instanceof Room l && right instanceof Room r) return l.getId() != null && l.getId().equals(r.getId());
        return left.equals(right);
    }

    private String groupName(Group group) {
        return group == null || group.getName() == null || group.getName().isBlank()
                ? "Группа"
                : group.getName();
    }

    private String teacherName(Teacher teacher) {
        if (teacher == null) return "";
        StringBuilder builder = new StringBuilder();
        if (teacher.getLastName() != null) builder.append(teacher.getLastName());
        if (teacher.getFirstName() != null && !teacher.getFirstName().isBlank()) {
            if (!builder.isEmpty()) builder.append(' ');
            builder.append(teacher.getFirstName().charAt(0)).append('.');
        }
        if (teacher.getMiddleName() != null && !teacher.getMiddleName().isBlank()) {
            if (!builder.isEmpty()) builder.append(' ');
            builder.append(teacher.getMiddleName().charAt(0)).append('.');
        }
        return builder.toString();
    }

    private String roomName(Room room) {
        if (room == null) return "Аудитория не указана";
        String number = room.getNumber() == null ? "" : room.getNumber();
        String building = room.getBuilding() == null ? "" : room.getBuilding();
        String value = (number + " " + building).trim();
        return value.isBlank() ? "Аудитория не указана" : value;
    }
}
