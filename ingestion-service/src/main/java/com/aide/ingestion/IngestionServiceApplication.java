package com.aide.ingestion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main application entry point for the Dedicated Ingestion Service.
 * Provides agentic auto-mapping with Spring AI, sandboxed live preview execution,
 * prefilled reference taxonomies, and streaming ingestion into analytical services.
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class IngestionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IngestionServiceApplication.class, args);
    }

    @org.springframework.context.annotation.Bean
    @org.springframework.context.annotation.Primary
    public org.springframework.web.client.RestTemplate restTemplate(
            com.aide.ingestion.config.InternalIdentitySigningInterceptor identitySigner) {
        return createRestTemplate(identitySigner, 120000);
    }

    @org.springframework.context.annotation.Bean("lifecycleRestTemplate")
    public org.springframework.web.client.RestTemplate lifecycleRestTemplate(
            com.aide.ingestion.config.InternalIdentitySigningInterceptor identitySigner,
            @org.springframework.beans.factory.annotation.Value("${ingestion.lifecycle.read-timeout-ms:600000}") int readTimeoutMs) {
        return createRestTemplate(identitySigner, readTimeoutMs);
    }

    private org.springframework.web.client.RestTemplate createRestTemplate(
            com.aide.ingestion.config.InternalIdentitySigningInterceptor identitySigner, int readTimeoutMs) {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);
        factory.setReadTimeout(readTimeoutMs);
        var restTemplate = new org.springframework.web.client.RestTemplate(factory);
        restTemplate.getInterceptors().add(identitySigner);
        return restTemplate;
    }
}

