package com.wol.backend.controller;

import com.wol.backend.dto.curriculum.CurriculumPlanDetail;
import com.wol.backend.dto.curriculum.CurriculumPlanRequest;
import com.wol.backend.dto.curriculum.CurriculumPlanSummary;
import com.wol.backend.service.CurriculumPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/curriculums")
public class CurriculumPlanController {

    private final CurriculumPlanService service;

    public CurriculumPlanController(CurriculumPlanService service) {
        this.service = service;
    }

    @GetMapping
    public List<CurriculumPlanSummary> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public CurriculumPlanDetail get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CurriculumPlanSummary create(@RequestBody CurriculumPlanRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public CurriculumPlanSummary update(@PathVariable UUID id,
                                        @RequestBody CurriculumPlanRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @PostMapping(value = "/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    public List<CurriculumPlanSummary> importJson(
            @RequestBody String json,
            @RequestParam(required = false) UUID curriculumId) {
        return service.importJson(json, curriculumId);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<CurriculumPlanSummary> importFile(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) UUID curriculumId) {
        return service.importFile(file, curriculumId);
    }
}
