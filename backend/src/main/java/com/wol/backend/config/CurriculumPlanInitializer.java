package com.wol.backend.config;

import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.CurriculumRepository;
import com.wol.backend.service.CurriculumPlanService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Component
public class CurriculumPlanInitializer implements ApplicationRunner {

    private final CurriculumPlanRepository repository;
    private final CurriculumPlanService service;
    private final CurriculumRepository curriculumRepository;

    public CurriculumPlanInitializer(CurriculumPlanRepository repository, CurriculumPlanService service, CurriculumRepository curriculumRepository) {
        this.repository = repository;
        this.service = service;
        this.curriculumRepository = curriculumRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        // Remove stale legacy curriculum entries when a real curriculum plan is assigned.
        curriculumRepository.deleteLegacyEntriesForGroupsWithAssignedPlan();
        if (repository.count() > 0) {
            return;
        }
        ClassPathResource resource = new ClassPathResource("gmu-study-plan.json");
        if (!resource.exists()) {
            return;
        }
        try (InputStream input = resource.getInputStream()) {
            String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            service.importJson(json, null);
        }
    }
}
