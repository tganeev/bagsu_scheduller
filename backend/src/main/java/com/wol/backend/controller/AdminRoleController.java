package com.wol.backend.controller;

import com.wol.backend.dto.rbac.RolePermissionsRequest;
import com.wol.backend.dto.rbac.RolePermissionsResponse;
import com.wol.backend.dto.rbac.RoleSummary;
import com.wol.backend.service.RbacService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/roles")
public class AdminRoleController {

    private final RbacService rbacService;

    public AdminRoleController(RbacService rbacService) {
        this.rbacService = rbacService;
    }

    @GetMapping
    public List<RoleSummary> list() {
        return rbacService.listRoles();
    }

    @GetMapping("/{id}/permissions")
    public RolePermissionsResponse permissions(@PathVariable UUID id) {
        return rbacService.getPermissions(id);
    }

    @PutMapping("/{id}/permissions")
    public RolePermissionsResponse updatePermissions(@PathVariable UUID id,
                                                     @RequestBody RolePermissionsRequest request) {
        return rbacService.updatePermissions(id, request);
    }
}
