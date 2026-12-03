package com.wol.backend.controller;

import com.wol.backend.dto.AiChatMessage;
import com.wol.backend.dto.AiChatRequest;
import com.wol.backend.dto.AiChatResponse;
import com.wol.backend.dto.PendingBulkDelete;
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

import java.util.List;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/admin/ai")
public class AiAssistantController {

    private static final Pattern CONFIRMATION = Pattern.compile(
            "(?iuU)^\\s*(?:да|ага|yes|подтвержда[а-я]*|удаля[а-я]*)(?:[\\s,.!].*)?$");
    private static final Pattern CANCELLATION = Pattern.compile(
            "(?iuU)^\\s*(?:нет|отмена|отменить|стоп|no)(?:[\\s,.!].*)?$");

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
            PendingBulkDelete pendingRequest = request.pendingBulkDelete();

            if (pendingRequest != null && isConfirmation(message)) {
                AiActionService.ActionResult result = aiActionService.confirmBulkDelete(pendingRequest);
                return ResponseEntity.ok(new AiChatResponse(result.reply()));
            }
            if (pendingRequest != null && isCancellation(message)) {
                return ResponseEntity.ok(new AiChatResponse("Массовое удаление отменено."));
            }

            List<AiChatMessage> history = request.history() == null ? List.of() : request.history();
            String context = contextBuilderService.buildContext(message, history);
            String historyPrompt = buildHistoryPrompt(history);
            String prompt = context + historyPrompt + "\n\nВопрос пользователя: " + message;
            String reply = ollamaService.askAi(prompt, OllamaService.SYSTEM_PROMPT);
            AiActionService.ActionResult action = aiActionService
                    .handleAction(reply, message)
                    .orElse(null);
            String response = action == null ? ensureJsonCodeBlock(reply) : action.reply();
            PendingBulkDelete pending = action == null ? null : action.pendingBulkDelete();
            if (containsLeakedContext(response)) {
                response = "⚠️ Не удалось распознать команду. Попробуйте переформулировать запрос "
                        + "(например: «Удали математику в пятницу»).";
                pending = null;
            }
            return ResponseEntity.ok(new AiChatResponse(response, pending));
        } catch (RestClientException exception) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new AiChatResponse("Ассистент недоступен. Проверьте запущена ли Ollama"));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(new AiChatResponse(exception.getMessage()));
        }
    }

    private boolean isConfirmation(String message) {
        return CONFIRMATION.matcher(message).matches();
    }

    private boolean isCancellation(String message) {
        return CANCELLATION.matcher(message).matches();
    }

    private String buildHistoryPrompt(List<AiChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return "";
        }

        StringBuilder prompt = new StringBuilder("\n\nИСТОРИЯ ДИАЛОГА:\n");
        int start = Math.max(0, history.size() - 6);
        for (int i = start; i < history.size(); i++) {
            AiChatMessage item = history.get(i);
            if (item == null || item.content() == null || item.content().isBlank()) {
                continue;
            }
            String role = "user".equalsIgnoreCase(item.role()) ? "Пользователь" : "Ассистент";
            prompt.append(role).append(": ").append(item.content().trim()).append("\n");
        }
        return prompt.toString();
    }

    private boolean containsLeakedContext(String response) {
        if (response == null || response.isBlank()) {
            return false;
        }
        String normalized = response.toLowerCase();
        return normalized.contains("контекст:")
                || normalized.contains("system prompt")
                || normalized.contains("правила:")
                || normalized.contains("сущности в системе")
                || normalized.contains("история диалога:");
    }

    private String ensureJsonCodeBlock(String reply) {
        String trimmed = reply.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}") && !trimmed.contains("```")) {
            return "```json\n" + trimmed + "\n```";
        }
        return trimmed;
    }
}
