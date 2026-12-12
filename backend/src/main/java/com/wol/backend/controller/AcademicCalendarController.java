package com.wol.backend.controller;

import com.wol.backend.dto.calendar.AcademicCalendarDto;
import com.wol.backend.dto.calendar.AcademicCalendarRequest;
import com.wol.backend.dto.calendar.DirectionOptionDto;
import com.wol.backend.entity.EducationForm;
import com.wol.backend.service.AcademicCalendarService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/academic-calendars")
public class AcademicCalendarController {

    private final AcademicCalendarService academicCalendarService;

    public AcademicCalendarController(AcademicCalendarService academicCalendarService) {
        this.academicCalendarService = academicCalendarService;
    }

    @GetMapping
    public List<AcademicCalendarDto> list(@RequestParam(required = false) String academicYear,
                                          @RequestParam(required = false) Integer course,
                                          @RequestParam(required = false) EducationForm educationForm) {
        return academicCalendarService.list(academicYear, course, educationForm);
    }

    @GetMapping("/directions")
    public List<DirectionOptionDto> directions() {
        return academicCalendarService.directions();
    }

    @GetMapping("/{id}")
    public AcademicCalendarDto get(@PathVariable UUID id) {
        return academicCalendarService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AcademicCalendarDto create(@RequestBody AcademicCalendarRequest request) {
        return academicCalendarService.create(request);
    }

    @PutMapping("/{id}")
    public AcademicCalendarDto update(@PathVariable UUID id, @RequestBody AcademicCalendarRequest request) {
        return academicCalendarService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        academicCalendarService.delete(id);
    }
}
