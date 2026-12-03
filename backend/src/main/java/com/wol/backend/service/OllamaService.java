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
