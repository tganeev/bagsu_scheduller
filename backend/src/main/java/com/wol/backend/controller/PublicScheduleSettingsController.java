package com.wol.backend.controller;

import com.wol.backend.dto.PublicScheduleSettingsDto;
import com.wol.backend.service.PublicScheduleSettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PublicScheduleSettingsController {

    private final PublicScheduleSettingsService service;

    public PublicScheduleSettingsController(PublicScheduleSettingsService service) {
        this.service = service;
    }

    @GetMapping("/public/schedule-settings")
    public PublicScheduleSettingsDto getPublic() {
        return service.get();
    }

    @GetMapping("/admin/public-schedule-settings")
    public PublicScheduleSettingsDto getAdmin() {
        return service.get();
    }

    @PutMapping("/admin/public-schedule-settings")
    public PublicScheduleSettingsDto update(@RequestBody PublicScheduleSettingsDto request) {
        return service.update(request);
    }
}
