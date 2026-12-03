package com.wol.backend.controller;

import com.wol.backend.dto.AiChatRequest;
import com.wol.backend.dto.AiChatResponse;
import com.wol.backend.service.AiActionService;
import com.wol.backend.service.ContextBuilderService;
import com.wol.backend.service.OllamaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

@RestController
@RequestMapping("/api/admin/ai")
public class AiAssistantController {

    private final OllamaService ollamaService;
    private final ContextBuilderService contextBuilderService;
    private final AiActionService aiActionService;

    public AiAssistantController(OllamaService ollamaService,
                                 ContextBuilderService contextBuilderService,
                                 AiActionService aiActionService) {
        this.ollamaService = ollamaService;
        this.contextBuilderService = contextBuilderService;
        this.aiActionService = aiActionService;
    }

    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chat(@RequestBody AiChatRequest request) {
        if (request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(new AiChatResponse("Сообщение не может быть пустым"));
        }

        try {
            String message = request.message().trim();
            String context = contextBuilderService.buildContext(message);
            String prompt = context + "\n\nВопрос пользователя: " + message;
            String reply = ollamaService.askAi(prompt, OllamaService.SYSTEM_PROMPT);
            String response = aiActionService.handleAction(reply, message)
                    .orElseGet(() -> ensureJsonCodeBlock(reply));
            return ResponseEntity.ok(new AiChatResponse(response));
        } catch (RestClientException exception) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new AiChatResponse("Ассистент недоступен. Проверьте запущена ли Ollama"));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(new AiChatResponse(exception.getMessage()));
        }
    }

    private String ensureJsonCodeBlock(String reply) {
        String trimmed = reply.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}") && !trimmed.contains("```")) {
            return "```json\n" + trimmed + "\n```";
        }
        return trimmed;
    }
}
