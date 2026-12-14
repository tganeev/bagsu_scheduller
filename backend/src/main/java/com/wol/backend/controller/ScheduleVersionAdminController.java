package com.wol.backend.controller;

import tools.jackson.databind.JsonNode;
import com.wol.backend.dto.ScheduleVersionResponse;
import com.wol.backend.service.ScheduleVersionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/schedule/versions")
public class ScheduleVersionAdminController {

    private final ScheduleVersionService scheduleVersionService;

    public ScheduleVersionAdminController(ScheduleVersionService scheduleVersionService) {
        this.scheduleVersionService = scheduleVersionService;
    }

    @GetMapping
    public List<ScheduleVersionResponse> listVersions() {
        return scheduleVersionService.listVersions();
    }

    @GetMapping("/{id}/report")
    public JsonNode getReport(@PathVariable UUID id) {
        return scheduleVersionService.getReport(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVersion(@PathVariable UUID id) {
        scheduleVersionService.deleteVersion(id);
    }
}
