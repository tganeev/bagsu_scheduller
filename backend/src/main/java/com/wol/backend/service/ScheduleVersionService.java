package com.wol.backend.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.wol.backend.dto.ScheduleVersionResponse;
import com.wol.backend.entity.ScheduleVersion;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.ScheduleVersionRepository;
import com.wol.backend.repository.TeacherReportRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ScheduleVersionService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleVersionService.class);
    private static final Pattern VERSION_NUMBER = Pattern.compile("(?i)^версия\\s+(\\d+)");

    private final ScheduleVersionRepository scheduleVersionRepository;
    private final ScheduleEntryRepository scheduleEntryRepository;
    private final TeacherReportRepository teacherReportRepository;
    private final ObjectMapper objectMapper;

    public ScheduleVersionService(ScheduleVersionRepository scheduleVersionRepository,
                                  ScheduleEntryRepository scheduleEntryRepository,
                                  TeacherReportRepository teacherReportRepository,
                                  ObjectMapper objectMapper) {
        this.scheduleVersionRepository = scheduleVersionRepository;
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.teacherReportRepository = teacherReportRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ScheduleVersionResponse> listVersions() {
        return scheduleVersionRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(version -> new ScheduleVersionResponse(
                        version.getId(),
                        versionNumber(version),
                        versionName(version),
                        version.getCreatedAt(),
                        version.getStatus(),
                        version.getIsActive(),
                        version.getPeriodStart(),
                        version.getPeriodEnd(),
                        scheduleEntryRepository.countByVersionId(version.getId()),
                        version.getGenerationReport() != null && !version.getGenerationReport().isBlank()))
                .toList();
    }

    @Transactional(readOnly = true)
    public JsonNode getReport(UUID versionId) {
        ScheduleVersion version = findVersion(versionId);
        String report = version.getGenerationReport();
        if (report != null && !report.isBlank()) {
            try {
                return objectMapper.readTree(report);
            } catch (Exception ex) {
                log.warn("Не удалось прочитать сохранённый отчёт версии {}", versionId, ex);
            }
        }
        ObjectNode fallback = objectMapper.createObjectNode();
        fallback.put("versionId", version.getId().toString());
        fallback.put("versionName", versionName(version));
        fallback.put("generatedCount", scheduleEntryRepository.countByVersionId(versionId));
        fallback.put("message", "Для этой версии отчёт генерации не сохранён");
        return fallback;
    }

    @Transactional
    public void deleteVersion(UUID versionId) {
        ScheduleVersion version = findVersion(versionId);
        List<UUID> entryIds = scheduleEntryRepository.findIdsByVersionId(versionId);
        if (!entryIds.isEmpty()) {
            teacherReportRepository.deleteByScheduleEntryIdIn(entryIds);
        }
        scheduleEntryRepository.deleteByVersionId(versionId);
        scheduleVersionRepository.delete(version);
    }

    private ScheduleVersion findVersion(UUID versionId) {
        return scheduleVersionRepository.findById(versionId)
                .orElseThrow(() -> new NotFoundException("Schedule version not found: " + versionId));
    }

    private Integer versionNumber(ScheduleVersion version) {
        if (version.getVersionNumber() != null) {
            return version.getVersionNumber();
        }
        return parseVersionNumber(version.getName());
    }

    private String versionName(ScheduleVersion version) {
        Integer number = versionNumber(version);
        return number == null ? version.getName() : "Версия " + number;
    }

    private Integer parseVersionNumber(String name) {
        if (name == null) return null;
        Matcher matcher = VERSION_NUMBER.matcher(name.trim());
        if (!matcher.find()) return null;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
