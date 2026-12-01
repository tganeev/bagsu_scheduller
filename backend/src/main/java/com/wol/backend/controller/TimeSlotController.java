package com.wol.backend.controller;

import com.wol.backend.entity.TimeSlot;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.TimeSlotRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/time-slots")
public class TimeSlotController {

    private final TimeSlotRepository timeSlotRepository;

    public TimeSlotController(TimeSlotRepository timeSlotRepository) {
        this.timeSlotRepository = timeSlotRepository;
    }

    @GetMapping
    public List<TimeSlot> getAll() {
        return timeSlotRepository.findAllByOrderByPairNumberAsc();
    }

    @GetMapping("/{id}")
    public TimeSlot getOne(@PathVariable UUID id) {
        return timeSlotRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Time slot not found"));
    }
}
