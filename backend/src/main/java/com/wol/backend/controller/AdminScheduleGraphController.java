package com.wol.backend.controller;

import com.wol.backend.dto.graph.ScheduleGraphResponse;
import com.wol.backend.service.ScheduleGraphService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/schedule")
public class AdminScheduleGraphController {

    private final ScheduleGraphService scheduleGraphService;

    public AdminScheduleGraphController(ScheduleGraphService scheduleGraphService) {
        this.scheduleGraphService = scheduleGraphService;
    }

    @GetMapping("/graph")
    public ScheduleGraphResponse graph(@RequestParam(required = false) UUID versionId) {
        return scheduleGraphService.build(versionId);
    }
}
