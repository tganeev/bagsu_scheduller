package com.wol.backend.dto.rbac;

import java.util.List;
import java.util.UUID;

public record RolePermissionsResponse(
        UUID roleId,
        String roleCode,
        String roleName,
        List<PermissionItem> permissions
) {
}
