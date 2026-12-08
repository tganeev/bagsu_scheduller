package com.wol.backend.dto.rbac;

import java.util.UUID;

public record RoleSummary(UUID id, String code, String name, boolean builtIn) {
}
