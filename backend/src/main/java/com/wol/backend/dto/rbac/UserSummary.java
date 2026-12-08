package com.wol.backend.dto.rbac;

import java.util.UUID;

public record UserSummary(
        UUID id,
        String login,
        String fullName,
        String role,
        String roleName,
        UUID teacherId,
        String teacherName
) {
}
