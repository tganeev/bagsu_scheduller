package com.wol.backend.controller;

import com.wol.backend.dto.curriculum.CurriculumImportResult;
import com.wol.backend.dto.curriculum.CurriculumImportSettingsDto;
import com.wol.backend.service.CurriculumImportSettingsService;
import com.wol.backend.service.CurriculumPlanService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/curriculum")
public class CurriculumImportController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final CurriculumPlanService planService;
    private final CurriculumImportSettingsService settingsService;

    public CurriculumImportController(CurriculumPlanService planService,
                                      CurriculumImportSettingsService settingsService) {
        this.planService = planService;
        this.settingsService = settingsService;
    }

    @PostMapping(value = "/import-excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CurriculumImportResult importExcel(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) UUID curriculumId) {
        return planService.importExcel(file, curriculumId);
    }

    @GetMapping("/import-settings")
    public CurriculumImportSettingsDto importSettings() {
        return settingsService.get();
    }

    @PutMapping("/import-settings")
    public CurriculumImportSettingsDto updateImportSettings(
            @RequestBody CurriculumImportSettingsDto request) {
        return settingsService.update(request);
    }

    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] template = settingsService.template();
        return ResponseEntity.status(HttpStatus.OK)
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("curriculum-import-template.xlsx")
                                .build()
                                .toString())
                .body(template);
    }
}
