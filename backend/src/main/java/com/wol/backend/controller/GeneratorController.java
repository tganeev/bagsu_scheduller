package com.wol.backend.controller;

import com.wol.backend.dto.GeneratorRequest;
import com.wol.backend.dto.GeneratorResult;
import com.wol.backend.dto.calendar.CalendarInfoResponse;
import com.wol.backend.service.ScheduleGeneratorService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/generator")
public class GeneratorController {

    private final ScheduleGeneratorService scheduleGeneratorService;

    public GeneratorController(ScheduleGeneratorService scheduleGeneratorService) {
        this.scheduleGeneratorService = scheduleGeneratorService;
    }

    @PostMapping("/run")
    public GeneratorResult run(@RequestBody GeneratorRequest request) {
        return scheduleGeneratorService.generate(request);
    }

    @PostMapping("/calendar-info")
    public CalendarInfoResponse calendarInfo(@RequestBody GeneratorRequest request) {
        return scheduleGeneratorService.calendarInfo(request);
    }
}
