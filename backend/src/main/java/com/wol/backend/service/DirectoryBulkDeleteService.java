package com.wol.backend.service;

import com.wol.backend.dto.BulkDeleteResult;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.RoomRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TeacherReportRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TeacherSubjectRepository;
import com.wol.backend.repository.TimeSlotRepository;
import com.wol.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class DirectoryBulkDeleteService {

    private final GroupRepository groupRepository;
    private final TeacherRepository teacherRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final TeacherReportRepository teacherReportRepository;
    private final UserRepository userRepository;
    private final GroupDeletionService groupDeletionService;
    private final TeacherSubjectRepository teacherSubjectRepository;

    public DirectoryBulkDeleteService(GroupRepository groupRepository,
                                      TeacherRepository teacherRepository,
                                      RoomRepository roomRepository,
                                      TimeSlotRepository timeSlotRepository,
                                      ScheduleEntryRepository scheduleEntryRepository,
                                      TeacherReportRepository teacherReportRepository,
                                      UserRepository userRepository,
                                      GroupDeletionService groupDeletionService,
                                      TeacherSubjectRepository teacherSubjectRepository) {
        this.groupRepository = groupRepository;
        this.teacherRepository = teacherRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.teacherReportRepository = teacherReportRepository;
        this.userRepository = userRepository;
        this.groupDeletionService = groupDeletionService;
        this.teacherSubjectRepository = teacherSubjectRepository;
    }

    @Transactional
    public BulkDeleteResult deleteGroups(Collection<UUID> ids) {
        int deleted = 0;
        for (UUID id : normalize(ids)) {
            if (groupRepository.existsById(id)) {
                groupDeletionService.delete(id);
                deleted++;
            }
        }
        return result(deleted, "Удалено групп");
    }

    @Transactional
    public BulkDeleteResult deleteTeachers(Collection<UUID> ids) {
        List<UUID> normalized = normalize(ids);
        int deleted = 0;
        for (UUID id : normalized) {
            if (!teacherRepository.existsById(id)) {
                continue;
            }
            deleteTeacherReports(scheduleEntryRepository.findIdsByTeacherId(id));
            scheduleEntryRepository.deleteByTeacherId(id);
            deleted++;
        }
        if (!normalized.isEmpty()) {
            userRepository.clearTeacherLinks(normalized);
            teacherSubjectRepository.deleteByTeacherIdIn(normalized);
        }
        teacherRepository.deleteAllById(normalized);
        return result(deleted, "Удалено преподавателей");
    }

    @Transactional
    public BulkDeleteResult deleteRooms(Collection<UUID> ids) {
        List<UUID> normalized = normalize(ids);
        int deleted = 0;
        for (UUID id : normalized) {
            if (!roomRepository.existsById(id)) {
                continue;
            }
            deleteTeacherReports(scheduleEntryRepository.findIdsByRoomId(id));
            scheduleEntryRepository.deleteByRoomId(id);
            deleted++;
        }
        roomRepository.deleteAllById(normalized);
        return result(deleted, "Удалено аудиторий");
    }

    @Transactional
    public BulkDeleteResult deleteTimeSlots(Collection<UUID> ids) {
        List<UUID> normalized = normalize(ids);
        int deleted = 0;
        for (UUID id : normalized) {
            if (!timeSlotRepository.existsById(id)) {
                continue;
            }
            deleteTeacherReports(scheduleEntryRepository.findIdsByTimeSlotId(id));
            scheduleEntryRepository.deleteByTimeSlotId(id);
            deleted++;
        }
        timeSlotRepository.deleteAllById(normalized);
        return result(deleted, "Удалено временных слотов");
    }

    private void deleteTeacherReports(List<UUID> scheduleEntryIds) {
        if (!scheduleEntryIds.isEmpty()) {
            teacherReportRepository.deleteByScheduleEntryIdIn(scheduleEntryIds);
        }
    }

    private BulkDeleteResult result(int deleted, String label) {
        return new BulkDeleteResult(deleted, label + ": " + deleted);
    }

    private List<UUID> normalize(Collection<UUID> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }
}
