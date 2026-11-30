package com.aide.ingestion.service;

import lombok.extern.slf4j.Slf4j;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class OllamaMappingClient {
    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final String model;
    private final int contextTokens;
    private final int outputTokens;

    @Value("${ingestion.ai.ollama.think:false}")
    private boolean think;

    @Value("${ingestion.ai.temperature:0.0}")
    private double temperature;

    @Value("${ingestion.ai.planning-temperature:${ingestion.ai.temperature:0.0}}")
    private double planningTemperature;

    @Value("${ingestion.ai.planning-think:false}")
    private boolean planningThink;

    private final java.util.concurrent.locks.ReentrantLock requestLock =
            new java.util.concurrent.locks.ReentrantLock(true);

    public OllamaMappingClient(
            @Qualifier("ollamaRestTemplate") RestTemplate restTemplate,
            @Value("${ingestion.ai.ollama.base-url}") String baseUrl,
            @Value("${ingestion.ai.ollama.model:gemma4:26b}") String model,
            @Value("${ingestion.ai.context-tokens:32768}") int contextTokens,
            @Value("${ingestion.ai.max-output-tokens:8192}") int outputTokens) {
        this.restTemplate = restTemplate;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.contextTokens = contextTokens;
        this.outputTokens = outputTokens;
    }

    public String complete(String system, String user) {
        return completeTask("mapping", system, user, outputTokens, null);
    }

    public String completeTask(
            String stage,
            String system,
            String user,
            int requestedOutput,
            Map<String, Object> schema) {
        if (requestedOutput < 1 || requestedOutput >= contextTokens)
            throw new IllegalArgumentException("Invalid model output budget");
        requestLock.lock();
        try {
            Map<String, Object> request = createRequest(system, user);
            @SuppressWarnings("unchecked")
            Map<String, Object> options = (Map<String, Object>) request.get("options");
            options.put("num_predict", requestedOutput);
            if (schema != null) {
                request.put("format", schema);
                request.put("think", planningThink);
                options.put("temperature", planningTemperature);
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<?, ?> response =
                    restTemplate.postForObject(
                            baseUrl + "/api/chat", new HttpEntity<>(request, headers), Map.class);
            if (response == null) {
                throw new IllegalStateException("Ollama returned an empty mapping response");
            }
            log.info(
                    "AI inference metrics stage={} traceId={} model={} promptTokens={}"
                        + " outputTokens={} totalDurationNs={} loadDurationNs={}"
                        + " promptDurationNs={} generationDurationNs={} doneReason={} reasoningEnabled={}",
                    stage,
                    MDC.get("traceId"),
                    response.get("model"),
                    response.get("prompt_eval_count"),
                    response.get("eval_count"),
                    response.get("total_duration"),
                    response.get("load_duration"),
                    response.get("prompt_eval_duration"),
                    response.get("eval_duration"),
                    response.get("done_reason"),
                    request.get("think"));
            if (!(response.get("message") instanceof Map<?, ?> message)) {
                throw new IllegalStateException("Ollama returned no mapping message");
            }
            if ("length".equals(response.get("done_reason")))
                throw new IllegalStateException(
                        "Model response exhausted its output budget before completing " + stage);
            String content =
                    message.get("content") == null ? "" : message.get("content").toString();
            if (content.isBlank()) {
                throw new IllegalStateException("Ollama returned no mapping content");
            }
            log.info(
                    "Ollama mapping completed model={} promptTokens={} outputTokens={}"
                        + " contextTokens={}",
                    response.get("model"),
                    response.get("prompt_eval_count"),
                    response.get("eval_count"),
                    contextTokens);

            return content;
        } finally {
            requestLock.unlock();
        }
    }

    Map<String, Object> createRequest(String system, String user) {
        List<Map<String, String>> messages = new ArrayList<>();
        if (system != null && !system.isBlank())
            messages.add(Map.of("role", "system", "content", system));
        messages.add(Map.of("role", "user", "content", user == null ? "" : user));

        Map<String, Object> options = new LinkedHashMap<>();
        options.put("temperature", temperature);
        options.put("num_ctx", contextTokens);
        options.put("num_predict", outputTokens);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("messages", messages);
        request.put("think", think);
        request.put("stream", false);
        request.put("options", options);
        return request;
    }
}
