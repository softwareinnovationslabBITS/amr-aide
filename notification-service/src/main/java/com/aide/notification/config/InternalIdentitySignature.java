package com.aide.notification.config;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

public final class InternalIdentitySignature {
    private InternalIdentitySignature() { }

    public static String sign(String secret, String method, String target, String userId,
                              String email, String role, String timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal(canonical(method, target, userId, email, role, timestamp).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not sign trusted user identity", exception);
        }
    }

    public static boolean verify(String secret, String method, String target, String userId,
                                 String email, String role, String timestamp, String signature) {
        if (secret == null || secret.isBlank() || timestamp == null || signature == null) return false;
        try {
            long issuedAt = Long.parseLong(timestamp);
            if (Math.abs(System.currentTimeMillis() - issuedAt) > 60_000L) return false;
            byte[] expected = sign(secret, method, target, userId, email, role, timestamp).getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.US_ASCII));
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static String canonical(String method, String target, String userId,
                                    String email, String role, String timestamp) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return String.join(".", encode(encoder, method), encode(encoder, target), encode(encoder, userId),
                encode(encoder, email), encode(encoder, role), encode(encoder, timestamp));
    }

    private static String encode(Base64.Encoder encoder, String value) {
        return encoder.encodeToString((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }
}
