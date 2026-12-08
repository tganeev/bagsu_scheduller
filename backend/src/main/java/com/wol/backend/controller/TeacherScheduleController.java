package com.wol.backend.controller;

import com.wol.backend.dto.conducted.ConductedLessonResponse;
import com.wol.backend.dto.conducted.ConductedStatusRequest;
import com.wol.backend.service.ConductedScheduleService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/teacher/schedule")
public class TeacherScheduleController {

    private final ConductedScheduleService service;

    public TeacherScheduleController(ConductedScheduleService service) {
        this.service = service;
    }

    @GetMapping
    public List<ConductedLessonResponse> week(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            Principal principal) {
        return service.teacherWeek(principal.getName(), weekStart);
    }

    @PutMapping("/{entryId}/status")
    public ConductedLessonResponse updateStatus(@PathVariable UUID entryId,
                                                @RequestBody ConductedStatusRequest request,
                                                Principal principal) {
        return service.updateTeacherStatus(principal.getName(), entryId, request.status());
    }
}
