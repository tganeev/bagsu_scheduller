package com.wol.backend.dto.rbac;

public record PermissionItem(String sectionCode, String label, boolean hasAccess) {
}
