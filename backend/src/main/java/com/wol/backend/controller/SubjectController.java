package com.wol.backend.controller;

import com.wol.backend.entity.Subject;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.SubjectRepository;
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
@RequestMapping("/api/subjects")
public class SubjectController {

    private final SubjectRepository subjectRepository;

    public SubjectController(SubjectRepository subjectRepository) {
        this.subjectRepository = subjectRepository;
    }

    @GetMapping
    public List<Subject> getAll() {
        return subjectRepository.findAll();
    }

    @GetMapping("/{id}")
    public Subject getOne(@PathVariable UUID id) {
        return subjectRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Subject not found"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Subject create(@RequestBody Subject subject) {
        subject.setId(null);
        return subjectRepository.save(subject);
    }

    @PutMapping("/{id}")
    public Subject update(@PathVariable UUID id, @RequestBody Subject subject) {
        Subject existing = subjectRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Subject not found"));
        existing.setName(subject.getName());
        return subjectRepository.save(existing);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        if (!subjectRepository.existsById(id)) {
            throw new NotFoundException("Subject not found");
        }
        subjectRepository.deleteById(id);
    }
}
