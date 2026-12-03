package com.wol.backend.dto;

import java.util.List;

public record AiChatRequest(String message, List<AiChatMessage> history,
                            PendingBulkDelete pendingBulkDelete) {
}
