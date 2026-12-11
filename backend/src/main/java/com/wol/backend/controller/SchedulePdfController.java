package com.wol.backend.controller;

import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.service.SchedulePdfService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/public/schedule")
public class SchedulePdfController {

    private final SchedulePdfService schedulePdfService;

    public SchedulePdfController(SchedulePdfService schedulePdfService) {
        this.schedulePdfService = schedulePdfService;
    }

    @GetMapping("/pdf")
    public ResponseEntity<byte[]> download(
            @RequestParam(required = false) UUID groupId,
            @RequestParam(required = false) String faculty,
            @RequestParam(required = false) java.util.List<String> faculties,
            @RequestParam(required = false) Integer course,
            @RequestParam(required = false) java.util.List<Integer> courses,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) java.util.List<String> levels,
            @RequestParam(required = false) String form,
            @RequestParam(required = false) java.util.List<String> forms,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) LocalDate weekStart,
            @RequestParam(required = false) UUID versionId,
            @RequestParam(required = false) ScheduleStatus status) {
        byte[] pdf = schedulePdfService.generate(groupId, faculty, faculties, course, courses, level, levels, form, forms,
                startDate, endDate, weekStart, versionId, status);
        String filename = groupId == null ? "schedule.pdf" : "schedule-" + groupId + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(filename, StandardCharsets.UTF_8)
                        .build().toString())
                .body(pdf);
    }
}
