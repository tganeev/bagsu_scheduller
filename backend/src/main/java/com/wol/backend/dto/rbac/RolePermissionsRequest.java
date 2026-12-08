package com.wol.backend.dto.rbac;

import java.util.List;

public record RolePermissionsRequest(List<PermissionUpdate> permissions) {

    public record PermissionUpdate(String sectionCode, boolean hasAccess) {
    }
}
