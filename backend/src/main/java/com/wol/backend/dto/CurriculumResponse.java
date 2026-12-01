package com.wol.backend.dto;

import java.util.List;
import java.util.UUID;

public record CurriculumResponse(
        UUID groupId,
        String groupName,
        List<CurriculumItem> items
) {}
