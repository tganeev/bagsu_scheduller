package com.wol.backend.dto;

import java.util.List;
import java.util.UUID;

public record AuthResponse(
        String token,
        String email,
        String name,
        String role,
        List<String> permissions,
        UUID teacherId
) {
}
