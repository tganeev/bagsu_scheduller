package com.wol.backend.dto.graph;

import java.util.List;
import java.util.UUID;

public record MergeJointLectureRequest(List<UUID> entryIds) {
}
