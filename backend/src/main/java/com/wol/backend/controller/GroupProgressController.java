package com.wol.backend.controller;

import com.wol.backend.dto.groups.GroupCurriculumResponse;
import com.wol.backend.dto.groups.GroupProgressResponse;
import com.wol.backend.service.GroupProgressService;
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
@RequestMapping("/api/admin/groups")
public class GroupProgressController {

    private final GroupProgressService service;

    public GroupProgressController(GroupProgressService service) {
        this.service = service;
    }

    @GetMapping
    public List<GroupProgressResponse.Summary> list(@RequestParam(required = false) String level,
                                                    @RequestParam(required = false) String form) {
        return service.list(level, form);
    }

    @GetMapping("/{id}")
    public GroupProgressResponse.Detail get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/{id}/curriculum")
    public GroupCurriculumResponse.Curriculum curriculum(@PathVariable UUID id) {
        return service.curriculum(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GroupProgressResponse.Detail create(@RequestBody GroupProgressResponse.UpsertRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public GroupProgressResponse.Detail update(@PathVariable UUID id,
                                               @RequestBody GroupProgressResponse.UpsertRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @PutMapping("/{id}/promote")
    public GroupProgressResponse.Detail promote(@PathVariable UUID id) {
        return service.promote(id);
    }
}
