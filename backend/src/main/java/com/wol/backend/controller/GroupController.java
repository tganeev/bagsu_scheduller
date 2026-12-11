package com.wol.backend.controller;

import com.wol.backend.entity.Group;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.service.GroupDeletionService;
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
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/groups")
public class GroupController {

    private final GroupRepository groupRepository;
    private final GroupDeletionService groupDeletionService;

    public GroupController(GroupRepository groupRepository, GroupDeletionService groupDeletionService) {
        this.groupRepository = groupRepository;
        this.groupDeletionService = groupDeletionService;
    }

    @GetMapping
    public List<Group> getAll(@RequestParam(required = false) String level,
                              @RequestParam(required = false) String form) {
        return groupRepository.findAll().stream()
                .filter(group -> level == null || level.isBlank() || level.equalsIgnoreCase(group.getEducationLevel()))
                .filter(group -> form == null || form.isBlank() || form.equalsIgnoreCase(group.getStudyForm()))
                .toList();
    }

    @GetMapping("/{id}")
    public Group getOne(@PathVariable UUID id) {
        return groupRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Group not found"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Group create(@RequestBody Group group) {
        group.setId(null);
        return groupRepository.save(group);
    }

    @PutMapping("/{id}")
    public Group update(@PathVariable UUID id, @RequestBody Group group) {
        Group existing = groupRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Group not found"));
        existing.setName(group.getName());
        existing.setFaculty(group.getFaculty());
        existing.setCourse(group.getCourse());
        existing.setStudyForm(group.getStudyForm());
        existing.setEducationLevel(group.getEducationLevel());
        return groupRepository.save(existing);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        if (!groupRepository.existsById(id)) {
            throw new NotFoundException("Group not found");
        }
        groupDeletionService.delete(id);
    }
}
