package com.wol.backend.config;

import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.service.CurriculumPlanService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Component
public class CurriculumPlanInitializer implements ApplicationRunner {

    private final CurriculumPlanRepository repository;
    private final CurriculumPlanService service;

    public CurriculumPlanInitializer(CurriculumPlanRepository repository, CurriculumPlanService service) {
        this.repository = repository;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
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
