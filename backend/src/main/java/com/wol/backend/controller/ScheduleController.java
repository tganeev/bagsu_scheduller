package com.wol.backend.controller;

import com.wol.backend.dto.BulkDeleteResult;
import com.wol.backend.dto.ConflictCheckRequest;
import com.wol.backend.dto.ConflictResponse;
import com.wol.backend.dto.PublishRequest;
import com.wol.backend.dto.PublishResponse;
import com.wol.backend.dto.ScheduleEntryRequest;
import com.wol.backend.dto.ScheduleEntryResponse;
import com.wol.backend.dto.ScheduleVersionResponse;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.service.ScheduleService;
import com.wol.backend.service.ScheduleVersionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final ScheduleVersionService scheduleVersionService;

    public ScheduleController(ScheduleService scheduleService,
                              ScheduleVersionService scheduleVersionService) {
        this.scheduleService = scheduleService;
        this.scheduleVersionService = scheduleVersionService;
    }

    @GetMapping
    public List<ScheduleEntryResponse> getSchedule(
            @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) LocalDate weekStart,
            @RequestParam UUID groupId,
            @RequestParam(required = false) ScheduleStatus status,
            @RequestParam(required = false) UUID versionId) {
        return scheduleService.getEntries(date, weekStart, groupId, status, versionId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ScheduleEntryResponse create(@RequestBody ScheduleEntryRequest request) {
        return scheduleService.create(request);
    }

    @PutMapping("/{id}")
    public ScheduleEntryResponse update(@PathVariable UUID id, @RequestBody ScheduleEntryRequest request) {
        return scheduleService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        scheduleService.delete(id);
    }

    @DeleteMapping("/bulk")
    public BulkDeleteResult bulkDelete(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate,
            @RequestParam(required = false) String faculty,
            @RequestParam(required = false) List<UUID> groupIds) {
        return scheduleService.bulkDelete(startDate, endDate, faculty, groupIds);
    }

    @PostMapping("/check-conflict")
    public ConflictResponse checkConflict(@RequestBody ConflictCheckRequest request) {
        return scheduleService.checkConflict(request);
    }

    @GetMapping("/master-view")
    public List<ScheduleEntryResponse> getMasterView(
            @RequestParam(required = false) String faculty,
            @RequestParam(required = false) List<String> faculties,
            @RequestParam(required = false) Integer course,
            @RequestParam(required = false) List<Integer> courses,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) List<String> levels,
            @RequestParam(required = false) String form,
            @RequestParam(required = false) List<String> forms,
            @RequestParam(required = false) LocalDate weekStart,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) ScheduleStatus status,
            @RequestParam(required = false) UUID versionId) {
        return scheduleService.getMasterViewEntries(faculty, faculties, course, courses, level, levels, form, forms,
                weekStart, startDate, endDate, status, versionId);
    }

    @GetMapping("/versions")
    public List<ScheduleVersionResponse> getVersions() {
        return scheduleVersionService.listVersions();
    }

    @PostMapping("/versions/{id}/publish")
    public PublishResponse publishVersion(@PathVariable UUID id) {
        return scheduleService.publishVersion(id);
    }

    @PostMapping("/publish")
    public PublishResponse publish(@RequestBody PublishRequest request) {
        return scheduleService.publish(request.weekStart(), request.groupId(), request.faculty(), request.course());
    }
}
