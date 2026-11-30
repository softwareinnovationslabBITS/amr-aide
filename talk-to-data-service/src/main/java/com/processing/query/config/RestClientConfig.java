/**
 * Configures HTTP clients for outbound service calls.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.processing.query.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean
    public RestTemplate restTemplate(
            RestTemplateBuilder builder,
            @Value("${query.http.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${query.http.read-timeout-ms:35000}") long readTimeoutMs,
            InternalIdentitySigningInterceptor identitySigner) {
        return builder
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .readTimeout(Duration.ofMillis(readTimeoutMs))
                .additionalInterceptors(identitySigner)
                .build();
    }
}
