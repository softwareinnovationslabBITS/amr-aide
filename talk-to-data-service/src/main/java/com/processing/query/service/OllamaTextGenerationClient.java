package com.processing.query.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class OllamaTextGenerationClient {
    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final String model;
    private final int contextTokens;

    public OllamaTextGenerationClient(
            RestTemplateBuilder builder,
            @Value("${query.ollama.base-url}") String baseUrl,
            @Value("${query.ollama.model}") String model,
            @Value("${query.ollama.num-ctx}") int contextTokens,
            @Value("${query.ollama.connect-timeout-ms:10000}") long connectTimeoutMs,
            @Value("${query.ollama.read-timeout-ms:300000}") long readTimeoutMs) {
        this.restTemplate = builder
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .readTimeout(Duration.ofMillis(readTimeoutMs))
                .build();
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.contextTokens = contextTokens;
    }

    public String generate(String prompt, int requestedOutputTokens, String format, boolean reasoningEnabled) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Ollama prompt must not be blank");
        }
        int outputTokens = Math.max(1, requestedOutputTokens);
        int estimatedInputTokens = (prompt.length() + 3) / 4;
        if (estimatedInputTokens + outputTokens > contextTokens) {
            throw new IllegalArgumentException("Estimated Ollama input and output exceed the configured context window");
        }

        Map<String, Object> options = Map.of(
                "temperature", 0,
                "num_ctx", contextTokens,
                "num_predict", outputTokens);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        request.put("stream", false);
        request.put("think", reasoningEnabled);
        request.put("options", options);
        if (format != null && !format.isBlank()) {
            request.put("format", format);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<?, ?> response = restTemplate.postForObject(
                baseUrl + "/api/chat", new HttpEntity<>(request, headers), Map.class);
        if (response == null) {
            throw new IllegalStateException("Ollama returned an empty response");
        }
        Object rawMessage = response.get("message");
        String content = rawMessage instanceof Map<?, ?> message && message.get("content") != null
                ? String.valueOf(message.get("content")).trim() : "";
        int reasoningCharacters = rawMessage instanceof Map<?, ?> message && message.get("thinking") instanceof String thinking
                ? thinking.length() : 0;
        log.info("AI inference metrics stage=ttd model={} reasoningEnabled={} reasoningCharacters={} answerCharacters={} promptTokens={} outputTokens={} totalDurationNs={} loadDurationNs={} promptDurationNs={} generationDurationNs={} doneReason={}",
                response.get("model"), reasoningEnabled, reasoningCharacters, content.length(),
                response.get("prompt_eval_count"), response.get("eval_count"),
                response.get("total_duration"), response.get("load_duration"), response.get("prompt_eval_duration"),
                response.get("eval_duration"), response.get("done_reason"));
        if (content.isBlank()) {
            throw new IllegalStateException("Ollama returned no answer: reasoningEnabled=" + reasoningEnabled
                    + ", outputTokenLimit=" + outputTokens + ", doneReason=" + response.get("done_reason"));
        }

        Object responseModel = response.get("model");
        log.info("Ollama response model={} inputChars={} estimatedInputTokens={} outputTokenLimit={} promptTokens={} outputTokens={}",
                responseModel != null ? responseModel : model, prompt.length(), estimatedInputTokens, outputTokens,
                response.get("prompt_eval_count"), response.get("eval_count"));

        return content;
    }
}
