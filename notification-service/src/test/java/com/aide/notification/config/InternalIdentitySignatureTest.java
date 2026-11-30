package com.aide.notification.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InternalIdentitySignatureTest {
    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void validatesRequestBoundRecentSignatures() {
        String timestamp = Long.toString(System.currentTimeMillis());
        String signature = InternalIdentitySignature.sign(SECRET, "GET", "/api/query?includeExtras=true",
                "42", "user@example.org", "ADMIN", timestamp);

        assertTrue(InternalIdentitySignature.verify(SECRET, "GET", "/api/query?includeExtras=true",
                "42", "user@example.org", "ADMIN", timestamp, signature));
        assertFalse(InternalIdentitySignature.verify(SECRET, "POST", "/api/query?includeExtras=true",
                "42", "user@example.org", "ADMIN", timestamp, signature));
        assertFalse(InternalIdentitySignature.verify(SECRET, "GET", "/api/query?includeExtras=false",
                "42", "user@example.org", "ADMIN", timestamp, signature));
        assertFalse(InternalIdentitySignature.verify("different-secret", "GET", "/api/query?includeExtras=true",
                "42", "user@example.org", "ADMIN", timestamp, signature));
        assertFalse(InternalIdentitySignature.verify(SECRET, "GET", "/api/query?includeExtras=true",
                "42", "user@example.org", "ADMIN", "1", signature));
    }
}
