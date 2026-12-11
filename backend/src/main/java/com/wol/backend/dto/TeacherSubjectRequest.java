package com.wol.backend.dto;

import java.util.UUID;

public record TeacherSubjectRequest(UUID teacherId, UUID subjectId) {}
