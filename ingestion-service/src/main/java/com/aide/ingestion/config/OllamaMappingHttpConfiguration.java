package com.aide.ingestion.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

@Configuration
public class OllamaMappingHttpConfiguration {
    @Bean("ollamaRestTemplate")
    public RestTemplate ollamaRestTemplate(
            @Value("${ingestion.ai.ollama.connect-timeout-ms:10000}") int connectTimeout,
            @Value("${ingestion.ai.ollama.read-timeout-ms:600000}") int readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return new RestTemplate(factory);
    }
}
