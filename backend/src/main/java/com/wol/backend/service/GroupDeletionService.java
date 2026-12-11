package com.wol.backend.service;

import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TeacherReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class GroupDeletionService {

    private final GroupRepository groupRepository;
    private final CurriculumRepository curriculumRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final TeacherReportRepository teacherReportRepository;

    public GroupDeletionService(GroupRepository groupRepository,
                                CurriculumRepository curriculumRepository,
                                ScheduleEntryRepository scheduleEntryRepository,
                                TeacherReportRepository teacherReportRepository) {
        this.groupRepository = groupRepository;
        this.curriculumRepository = curriculumRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.teacherReportRepository = teacherReportRepository;
    }

    @Transactional
    public void delete(UUID id) {
        if (!groupRepository.existsById(id)) {
            throw new NotFoundException("Group not found");
        }

        List<UUID> entryIds = scheduleEntryRepository.findByGroupId(id).stream()
                .map(ScheduleEntry::getId)
                .toList();
        if (!entryIds.isEmpty()) {
            teacherReportRepository.deleteByScheduleEntryIdIn(entryIds);
        }
        scheduleEntryRepository.deleteByGroupId(id);
        curriculumRepository.deleteByGroupId(id);
        groupRepository.deleteById(id);
    }
}
