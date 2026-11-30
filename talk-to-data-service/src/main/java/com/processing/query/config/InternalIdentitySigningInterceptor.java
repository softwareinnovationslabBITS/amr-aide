package com.processing.query.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;

@Component
public class InternalIdentitySigningInterceptor implements ClientHttpRequestInterceptor {
    private final String secret;

    public InternalIdentitySigningInterceptor(@Value("${jwt.secret}") String secret) {
        this.secret = secret;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        var headers = request.getHeaders();
        String userId = headers.getFirst("X-User-ID");
        String role = headers.getFirst("X-User-Role");
        if (userId != null && role != null) {
            String email = headers.getFirst("X-User-Email");
            String timestamp = Long.toString(System.currentTimeMillis());
            URI uri = request.getURI();
            String target = uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
            headers.set("X-Identity-Timestamp", timestamp);
            headers.set("X-Identity-Signature", InternalIdentitySignature.sign(
                    secret, request.getMethod().name(), target, userId, email, role, timestamp));
        }
        return execution.execute(request, body);
    }
}
