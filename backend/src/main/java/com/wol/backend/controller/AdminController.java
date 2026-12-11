package com.wol.backend.controller;

import com.wol.backend.config.DataSeeder;
import com.wol.backend.dto.CurriculumItem;
import com.wol.backend.dto.CurriculumRequest;
import com.wol.backend.dto.CurriculumResponse;
import com.wol.backend.dto.DashboardStatsResponse;
import com.wol.backend.dto.WorkloadItem;
import com.wol.backend.dto.WorkloadNormRequest;
import com.wol.backend.service.AdminService;
import com.wol.backend.service.ReferenceScheduleImporter;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final DataSeeder dataSeeder;
    private final ReferenceScheduleImporter referenceScheduleImporter;

    public AdminController(AdminService adminService, DataSeeder dataSeeder,
                           ReferenceScheduleImporter referenceScheduleImporter) {
        this.adminService = adminService;
        this.dataSeeder = dataSeeder;
        this.referenceScheduleImporter = referenceScheduleImporter;
    }

    @GetMapping("/dashboard-stats")
    public DashboardStatsResponse getDashboardStats() {
        return adminService.getDashboardStats();
    }

    @GetMapping("/workload")
    public List<WorkloadItem> getWorkload() {
        return adminService.getWorkload();
    }

    @PutMapping("/workload/{teacherId}")
    public WorkloadItem updateWorkloadNorm(@PathVariable UUID teacherId, @RequestBody WorkloadNormRequest request) {
        return adminService.updateWorkloadNorm(teacherId, request.maxPairsPerWeek());
    }

    @GetMapping("/curriculum/{groupId}")
    public CurriculumResponse getCurriculum(@PathVariable UUID groupId) {
        return adminService.getCurriculum(groupId);
    }

    @PostMapping("/curriculum")
    @ResponseStatus(HttpStatus.CREATED)
    public CurriculumItem createCurriculum(@RequestBody CurriculumRequest request) {
        return adminService.createCurriculum(request);
    }

    @PutMapping("/curriculum/{id}")
    public CurriculumItem updateCurriculum(@PathVariable UUID id, @RequestBody CurriculumRequest request) {
        return adminService.updateCurriculum(id, request);
    }

    @DeleteMapping("/curriculum/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCurriculum(@PathVariable UUID id) {
        adminService.deleteCurriculum(id);
    }

    @PostMapping("/generate-mock-data")
    public Map<String, String> generateMockData() {
        dataSeeder.generateMockData();
        return Map.of("message", "Тестовые данные сгенерированы");
    }

    @PostMapping("/import-reference-schedule")
    public Map<String, String> importReferenceSchedule() {
        ReferenceScheduleImporter.ImportResult result = referenceScheduleImporter.importIfNeeded();
        return Map.of("message", "Импорт эталона завершён. Пар добавлено: " + result.scheduleEntries()
                + ", учебных планов: " + result.curricula());
    }
}
