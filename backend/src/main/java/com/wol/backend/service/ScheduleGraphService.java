package com.wol.backend.service;

import com.wol.backend.dto.graph.JointLectureCandidate;
import com.wol.backend.dto.graph.ScheduleGraphConflictHub;
import com.wol.backend.dto.graph.ScheduleGraphEdge;
import com.wol.backend.dto.graph.ScheduleGraphNode;
import com.wol.backend.dto.graph.ScheduleGraphResponse;
import com.wol.backend.entity.JointLecture;
import com.wol.backend.repository.JointLectureRepository;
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
    private final JointLectureRepository jointLectureRepository;

    public ScheduleGraphService(ScheduleEntryRepository scheduleEntryRepository,
                                ScheduleVersionRepository scheduleVersionRepository,
                                TeacherReportRepository teacherReportRepository,
                                JointLectureRepository jointLectureRepository) {
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.scheduleVersionRepository = scheduleVersionRepository;
        this.teacherReportRepository = teacherReportRepository;
        this.jointLectureRepository = jointLectureRepository;
    }

    @Transactional(readOnly = true)
    public ScheduleGraphResponse build(UUID versionId) {
        ScheduleVersion version = resolveVersion(versionId);
        if (version == null) {
            return new ScheduleGraphResponse(null, null, null, List.of(), List.of(), List.of(), List.of());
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

        List<ScheduleGraphConflictHub> hubs = buildHubs(entries);

        return new ScheduleGraphResponse(
                version.getId(),
                version.getName(),
                version.getStatus() == null ? null : version.getStatus().name(),
                nodes,
                new ArrayList<>(edges.values()),
                hubs,
                hubs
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
        if (sameJointLecture(entry, other)) return reasons;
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
        if (sameJointLecture(left, right)) return reasons;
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

    private boolean sameJointLecture(ScheduleEntry left, ScheduleEntry right) {
        return left.getJointLecture() != null
                && left.getJointLecture().getId() != null
                && right.getJointLecture() != null
                && left.getJointLecture().getId().equals(right.getJointLecture().getId());
    }

    private List<ScheduleGraphConflictHub> buildHubs(List<ScheduleEntry> entries) {
        Map<String, List<ScheduleEntry>> buckets = new LinkedHashMap<>();
        for (ScheduleEntry entry : entries) {
            buckets.computeIfAbsent(bucketKey(entry), key -> new ArrayList<>()).add(entry);
        }
        List<ScheduleGraphConflictHub> hubs = new ArrayList<>();
        for (List<ScheduleEntry> bucket : buckets.values()) {
            for (int i = 0; i < bucket.size(); i++) {
                for (int j = i + 1; j < bucket.size(); j++) {
                    if (conflictSummary(bucket.get(i), bucket.get(j)).isEmpty()) {
                        continue;
                    }
                    hubs.add(buildHub(bucket));
                    i = bucket.size();
                    break;
                }
            }
        }
        return hubs;
    }

    private ScheduleGraphConflictHub buildHub(List<ScheduleEntry> bucket) {
        ScheduleEntry first = bucket.get(0);
        String time = first.getTimeSlot() == null ? "" : first.getTimeSlot().getStartTime() + "-" + first.getTimeSlot().getEndTime();
        List<String> resourceLabels = new ArrayList<>();
        String teacher = commonTeacher(bucket);
        String room = commonRoom(bucket);
        if (teacher != null) resourceLabels.add(teacher);
        if (room != null) resourceLabels.add("Ауд. " + room);
        if (!time.isBlank()) resourceLabels.add(time);
        String label = resourceLabels.isEmpty() ? "Конфликт" : String.join(" / ", resourceLabels);
        String id = "hub|" + bucketKey(first) + "|" + String.join("|", resourceLabels);
        return new ScheduleGraphConflictHub(
                id,
                label,
                resourceLabels,
                bucket.stream().map(entry -> entry.getId().toString()).toList()
        );
    }

    private String commonTeacher(List<ScheduleEntry> entries) {
        Teacher first = entries.get(0).getTeacher();
        if (first == null || first.getId() == null) return null;
        boolean same = entries.stream().allMatch(e -> e.getTeacher() != null && first.getId().equals(e.getTeacher().getId()));
        return same ? teacherName(first) : null;
    }

    private String commonRoom(List<ScheduleEntry> entries) {
        Room first = entries.get(0).getRoom();
        if (first == null || first.getId() == null) return null;
        boolean same = entries.stream().allMatch(e -> e.getRoom() != null && first.getId().equals(e.getRoom().getId()));
        return same ? roomName(first) : null;
    }

    @Transactional(readOnly = true)
    public List<JointLectureCandidate> jointLectureCandidates(UUID versionId) {
        ScheduleVersion version = resolveVersion(versionId);
        if (version == null) return List.of();
        List<ScheduleEntry> entries = scheduleEntryRepository.findGraphByVersionId(version.getId());
        Map<String, List<ScheduleEntry>> grouped = new LinkedHashMap<>();
        for (ScheduleEntry entry : entries) {
            if (entry.getJointLecture() != null) continue;
            if (entry.getSubject() == null || entry.getTeacher() == null || entry.getTimeSlot() == null || entry.getDate() == null) continue;
            String key = entry.getDate() + "|" + entry.getTimeSlot().getId() + "|" + entry.getSubject().getId() + "|" + entry.getTeacher().getId();
            grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
        }
        List<JointLectureCandidate> result = new ArrayList<>();
        for (Map.Entry<String, List<ScheduleEntry>> item : grouped.entrySet()) {
            List<ScheduleEntry> list = item.getValue();
            Map<UUID, String> groups = new LinkedHashMap<>();
            for (ScheduleEntry entry : list) {
                if (entry.getGroup() != null && entry.getGroup().getId() != null) {
                    groups.put(entry.getGroup().getId(), groupName(entry.getGroup()));
                }
            }
            if (groups.size() < 2) continue;
            ScheduleEntry first = list.get(0);
            String room = commonRoom(list);
            String time = first.getTimeSlot() == null ? "" : first.getTimeSlot().getStartTime() + "–" + first.getTimeSlot().getEndTime();
            String label = "Общая лекция: " + groups.size() + " групп";
            result.add(new JointLectureCandidate(
                    item.getKey(),
                    label,
                    first.getSubject() == null ? "Дисциплина" : first.getSubject().getName(),
                    teacherName(first.getTeacher()),
                    room == null ? "Аудитория не единая" : room,
                    first.getDate().toString(),
                    first.getTimeSlot() == null ? null : first.getTimeSlot().getPairNumber(),
                    time,
                    list.stream().map(ScheduleEntry::getId).toList(),
                    new ArrayList<>(groups.values())
            ));
        }
        result.sort((a, b) -> {
            int d = String.valueOf(a.date()).compareTo(String.valueOf(b.date()));
            if (d != 0) return d;
            return Integer.compare(a.pairNumber() == null ? 99 : a.pairNumber(), b.pairNumber() == null ? 99 : b.pairNumber());
        });
        return result;
    }

    @Transactional
    public JointLectureCandidate mergeJointLecture(List<UUID> entryIds) {
        if (entryIds == null || entryIds.size() < 2) {
            throw new IllegalArgumentException("Нужно выбрать минимум 2 занятия для объединения");
        }
        List<ScheduleEntry> entries = scheduleEntryRepository.findAllById(entryIds);
        if (entries.size() != new LinkedHashSet<>(entryIds).size()) {
            throw new NotFoundException("Некоторые занятия не найдены");
        }
        ScheduleEntry first = entries.get(0);
        for (ScheduleEntry entry : entries) {
            if (entry.getVersion() == null || first.getVersion() == null || !first.getVersion().getId().equals(entry.getVersion().getId())) {
                throw new IllegalArgumentException("Можно объединять только занятия одной версии");
            }
            if (entry.getDate() == null || !entry.getDate().equals(first.getDate())) {
                throw new IllegalArgumentException("Занятия должны быть в один день");
            }
            if (entry.getTimeSlot() == null || first.getTimeSlot() == null || !entry.getTimeSlot().getId().equals(first.getTimeSlot().getId())) {
                throw new IllegalArgumentException("Занятия должны быть в одном временном слоте");
            }
            if (entry.getSubject() == null || first.getSubject() == null || !entry.getSubject().getId().equals(first.getSubject().getId())) {
                throw new IllegalArgumentException("Занятия должны быть по одной дисциплине");
            }
            if (entry.getTeacher() == null || first.getTeacher() == null || !entry.getTeacher().getId().equals(first.getTeacher().getId())) {
                throw new IllegalArgumentException("Занятия должны быть у одного преподавателя");
            }
        }
        JointLecture jointLecture = jointLectureRepository.save(new JointLecture());
        for (ScheduleEntry entry : entries) {
            entry.setJointLecture(jointLecture);
        }
        scheduleEntryRepository.saveAll(entries);
        List<JointLectureCandidate> candidates = jointLectureCandidates(first.getVersion().getId());
        return new JointLectureCandidate(
                "merged|" + jointLecture.getId(),
                "Общая лекция: " + entries.size() + " групп",
                first.getSubject() == null ? "Дисциплина" : first.getSubject().getName(),
                teacherName(first.getTeacher()),
                commonRoom(entries) == null ? "Аудитория не единая" : commonRoom(entries),
                first.getDate().toString(),
                first.getTimeSlot() == null ? null : first.getTimeSlot().getPairNumber(),
                first.getTimeSlot() == null ? "" : first.getTimeSlot().getStartTime() + "–" + first.getTimeSlot().getEndTime(),
                entries.stream().map(ScheduleEntry::getId).toList(),
                entries.stream().map(e -> groupName(e.getGroup())).distinct().toList()
        );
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
