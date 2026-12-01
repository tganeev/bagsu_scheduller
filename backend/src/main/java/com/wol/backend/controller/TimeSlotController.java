package com.wol.backend.controller;

import com.wol.backend.entity.TimeSlot;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.TimeSlotRepository;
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

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TimeSlot create(@RequestBody TimeSlot timeSlot) {
        timeSlot.setId(null);
        return timeSlotRepository.save(timeSlot);
    }

    @PutMapping("/{id}")
    public TimeSlot update(@PathVariable UUID id, @RequestBody TimeSlot timeSlot) {
        TimeSlot existing = timeSlotRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Time slot not found"));
        existing.setPairNumber(timeSlot.getPairNumber());
        existing.setStartTime(timeSlot.getStartTime());
        existing.setEndTime(timeSlot.getEndTime());
        return timeSlotRepository.save(existing);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        if (!timeSlotRepository.existsById(id)) {
            throw new NotFoundException("Time slot not found");
        }
        timeSlotRepository.deleteById(id);
    }
}
