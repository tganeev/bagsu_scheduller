package com.wol.backend.controller;

import com.wol.backend.dto.rbac.UserRequest;
import com.wol.backend.dto.rbac.UserSummary;
import com.wol.backend.service.RbacService;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final RbacService rbacService;

    public AdminUserController(RbacService rbacService) {
        this.rbacService = rbacService;
    }

    @GetMapping
    public List<UserSummary> list() {
        return rbacService.listUsers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserSummary create(@RequestBody UserRequest request) {
        return rbacService.createUser(request);
    }

    @PutMapping("/{id}")
    public UserSummary update(@PathVariable UUID id, @RequestBody UserRequest request) {
        return rbacService.updateUser(id, request);
    }
}
