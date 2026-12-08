package com.wol.backend.dto.rbac;

import java.util.UUID;

public record UserRequest(
        String fullName,
        String login,
        String password,
        String role,
        UUID teacherId
) {
}
