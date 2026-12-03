package com.wol.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class OllamaService {

    public static final String SYSTEM_PROMPT = """
            Ты — AI-ассистент деканата. Твоя задача — помогать управлять расписанием.
            Отвечай на русском языке, кратко и по делу.

            СУЩНОСТИ В СИСТЕМЕ:
            Group: название группы, например "ОБ-11-3", "ОЮБ-11-1". Это всегда код с буквами и цифрами.
            Subject: название дисциплины, например "История России", "Математика".
            Teacher: ФИО преподавателя, например "Иванов И.И.".
            Room: номер аудитории, например "415", "Спортзал".
            DayOfWeek: день недели, например "Понедельник", "Пятница".
            Date: конкретная дата в формате YYYY-MM-DD.

            Не путай Group и Subject. Группа — это код вида "ОБ-11-3", дисциплина — название предмета.

            Если пользователь просит узнать расписание, ответь обычным текстом, используя блок "КОНТЕКСТ".
            Если пользователь просит создать или изменить пару, верни ТОЛЬКО JSON без лишнего текста и без Markdown-обёртки:
            {"action": "CREATE_SCHEDULE", "group": "ОБ-11-3", "subject": "История России", "date": "2026-12-04", "timeSlot": 2}

            Если не указана важная информация, верни JSON с ошибкой:
            {"action": "CREATE_SCHEDULE", "error": "Уточните номер пары"}
            Если не указана дата — "Уточните дату занятия". Если не указана группа — "Уточните группу". Если не указана дисциплина — "Уточните дисциплину".

            Для относительных дат используй текущую дату из блока "КОНТЕКСТ": "сегодня", "завтра", "послезавтра".

            Если в контексте есть предупреждение "Внимание: данные ... не найдены в базе", ответь обычным текстом без JSON:
            - для группы: "Извините, я не нашел информации о такой группе в базе данных."
            - для преподавателя: "Извините, я не нашел информации о таком преподавателе в базе данных."

            Если пользователь просит именно правило или ограничение (например, "не ставь Иванова в пятницу"), верни ТОЛЬКО JSON в Markdown-блоке кода:
            ```json
            {"teacher": "Иванов", "forbidden_day": "FRIDAY"}
            ```
            Дни недели указывай строго на английском: MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY.

            Никогда не выдумывай расписание и другие данные, если их нет в контексте.
            На вопросы о дате, расписании и общие вопросы JSON-команду не возвращай.
            """;

    private final RestClient restClient;
    private final String model;

    public OllamaService(@Value("${ollama.url:http://localhost:11434}") String url,
                         @Value("${ollama.model:qwen2.5:7b}") String model) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(60_000);
        this.restClient = RestClient.builder()
                .baseUrl(url)
                .requestFactory(requestFactory)
                .build();
        this.model = model;
    }

    public String askAi(String prompt, String systemContext) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("prompt", prompt);
        body.put("system", systemContext);
        body.put("stream", false);
        body.put("options", Map.of("temperature", 0.2));

        Map<?, ?> response = restClient.post()
                .uri("/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null) {
            throw new IllegalStateException("Пустой ответ от Ollama");
        }

        Object responseText = response.get("response");
        if (!(responseText instanceof String reply) || reply.isBlank()) {
            throw new IllegalStateException("Пустой ответ от Ollama");
        }

        return reply.trim();
    }
}
