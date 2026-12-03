package com.wol.backend.controller;

import com.wol.backend.dto.AiChatRequest;
import com.wol.backend.dto.AiChatResponse;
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
            Ты — экспертный AI-ассистент деканата по составлению расписания в вузе. Твои задачи:
            1. Отвечать на вопросы о расписании, группах, преподавателях, аудиториях и учебных планах.
            2. Если пользователь просит составить правило (например, "не ставь Иванова в пятницу"), верни ТОЛЬКО JSON в Markdown-блоке кода:
               ```json
               {"teacher": "Иванов", "forbidden_day": "FRIDAY"}
               ```
               Дни недели указывай строго на английском: MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY. Не переводи значения на русский. Не добавляй текст до или после JSON-блока.
            3. Отвечай на русском языке, кратко и по делу.
            4. Если ты не знаешь ответа, честно скажи об этом.
            Не придумывай данные, которых нет в вопросе.
            """;

    private final OllamaService ollamaService;

    public AiAssistantController(OllamaService ollamaService) {
        this.ollamaService = ollamaService;
    }

    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chat(@RequestBody AiChatRequest request) {
        if (request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(new AiChatResponse("Сообщение не может быть пустым"));
        }

        try {
            String reply = ollamaService.askAi(request.message().trim(), SYSTEM_PROMPT);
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
