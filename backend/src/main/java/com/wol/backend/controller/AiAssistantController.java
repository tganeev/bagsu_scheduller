package com.wol.backend.controller;

import com.wol.backend.dto.AiChatRequest;
import com.wol.backend.dto.AiChatResponse;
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

    private static final String SYSTEM_PROMPT = """
            Ты — AI-ассистент деканата университета. Твоя задача — помогать администраторам.
            Отвечай на русском языке, кратко и по делу.
            Если в блоке "КОНТЕКСТ" есть данные, используй их для ответа.
            Никогда не выдумывай расписание или другие данные, если их нет в контексте.
            Текущую дату, день недели и расписание бери только из блока "КОНТЕКСТ".

            Если в контексте есть предупреждение "Внимание: данные ... не найдены в базе", ответь только обычным текстом без JSON:
            - для группы: "Извините, я не нашел информации о такой группе в базе данных."
            - для преподавателя: "Извините, я не нашел информации о таком преподавателе в базе данных."

            JSON-правило возвращай ТОЛЬКО при явной просьбе создать правило или ограничение (например, "не ставь", "запрети", "составь правило"). В этом случае верни ТОЛЬКО Markdown-блок кода:
            ```json
            {"teacher": "Иванов", "forbidden_day": "FRIDAY"}
            ```
            Дни недели указывай строго на английском: MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY. Не переводи значения на русский. Не добавляй текст до или после JSON-блока.
            На вопросы о дате, расписании и общие вопросы JSON не возвращай.
            """;

    private final OllamaService ollamaService;
    private final ContextBuilderService contextBuilderService;

    public AiAssistantController(OllamaService ollamaService,
                                 ContextBuilderService contextBuilderService) {
        this.ollamaService = ollamaService;
        this.contextBuilderService = contextBuilderService;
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
            String reply = ollamaService.askAi(prompt, SYSTEM_PROMPT);
            return ResponseEntity.ok(new AiChatResponse(ensureJsonCodeBlock(reply)));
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
