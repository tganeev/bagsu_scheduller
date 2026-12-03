package com.wol.backend.dto;

public record AiChatResponse(String reply, PendingBulkDelete pendingBulkDelete) {

    public AiChatResponse(String reply) {
        this(reply, null);
    }
}
