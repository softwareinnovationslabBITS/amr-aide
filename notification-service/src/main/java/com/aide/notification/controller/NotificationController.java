package com.aide.notification.controller;

import com.aide.notification.config.InternalIdentitySignature;
import com.aide.notification.dto.BroadcastEmailRequest;
import com.aide.notification.dto.JobLifecycleEmailRequest;
import com.aide.notification.dto.NotificationResponse;
import com.aide.notification.dto.OtpEmailRequest;
import com.aide.notification.service.EmailSenderService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Slf4j
public class NotificationController {

    private final EmailSenderService emailSenderService;

    @Value("${iam.service.url}")
    private String iamServiceUrl;

    private final RestTemplate restTemplate;

    @Value("${jwt.secret}")
    private String identitySigningSecret;

    @PostMapping("/email/otp")
    public ResponseEntity<NotificationResponse> sendOtp(@RequestBody OtpEmailRequest request) {
        log.info(
                "Received request to send OTP email to: {} for purpose: {}",
                request.getEmail(),
                request.getPurpose());
        emailSenderService.sendOtpEmail(request);
        return ResponseEntity.ok(
                NotificationResponse.builder()
                        .status("QUEUED")
                        .recipientCount(1)
                        .message("OTP verification email dispatched")
                        .build());
    }

    @PostMapping("/events/ingestion")
    public ResponseEntity<NotificationResponse> sendIngestionNotification(
            @RequestBody JobLifecycleEmailRequest request) {
        log.info(
                "Received ingestion job event notification: job={}, event={}, to={}",
                request.getJobId(),
                request.getEventType(),
                request.getToEmail());
        emailSenderService.sendJobLifecycleEmail(request);
        return ResponseEntity.ok(
                NotificationResponse.builder()
                        .status("QUEUED")
                        .recipientCount(request.getToEmail() != null ? 1 : 0)
                        .message("Ingestion notification dispatched")
                        .build());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/broadcast")
    public ResponseEntity<NotificationResponse> broadcastMessage(
            @RequestBody BroadcastEmailRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String adminEmail,
            @RequestHeader(value = "X-User-ID", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String adminRole) {

        log.info(
                "Admin {} (ID: {}) initiated broadcast with subject: '{}', includeAdmins: {}",
                adminEmail,
                adminId,
                request.getSubject(),
                request.getIncludeAdmins());

        if (request.getSubject() == null
                || request.getSubject().isBlank()
                || request.getMessage() == null
                || request.getMessage().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(
                            NotificationResponse.builder()
                                    .status("FAILED")
                                    .message("Subject and message are required")
                                    .recipientCount(0)
                                    .build());
        }

        List<String> recipients =
                fetchRecipientsFromIam(
                        Boolean.TRUE.equals(request.getIncludeAdmins()),
                        adminId,
                        adminEmail,
                        adminRole);

        emailSenderService.sendBroadcastEmail(
                recipients, request.getSubject(), request.getMessage());

        return ResponseEntity.ok(
                NotificationResponse.builder()
                        .status("QUEUED")
                        .recipientCount(recipients.size())
                        .message("Broadcast dispatched to " + recipients.size() + " active users")
                        .build());
    }

    private List<String> fetchRecipientsFromIam(
            boolean includeAdmins, String adminId, String adminEmail, String adminRole) {
        List<String> recipientEmails = new ArrayList<>();
        try {
            HttpHeaders headers = new HttpHeaders();
            String userEmail =
                    adminEmail != null && !adminEmail.isBlank() ? adminEmail : "admin@amr.dev";
            String userId = adminId != null && !adminId.isBlank() ? adminId : "1";
            String role = adminRole != null && !adminRole.isBlank() ? adminRole : "ADMIN";
            headers.set("X-User-Email", userEmail);
            headers.set("X-User-ID", userId);
            headers.set("X-User-Role", role);

            String target = URI.create(iamServiceUrl + "/auth/users").getRawPath();
            String timestamp = Long.toString(System.currentTimeMillis());
            headers.set("X-Identity-Timestamp", timestamp);
            headers.set(
                    "X-Identity-Signature",
                    InternalIdentitySignature.sign(
                            identitySigningSecret,
                            HttpMethod.GET.name(),
                            target,
                            userId,
                            userEmail,
                            role,
                            timestamp));

            HttpEntity<Void> entity = new HttpEntity<>(headers);
            String url = iamServiceUrl + "/auth/users";

            ResponseEntity<List<Map<String, Object>>> response =
                    restTemplate.exchange(
                            url,
                            HttpMethod.GET,
                            entity,
                            new ParameterizedTypeReference<List<Map<String, Object>>>() {});

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                for (Map<String, Object> user : response.getBody()) {
                    String email = (String) user.get("email");
                    String recipientRole = (String) user.get("role");
                    Boolean isActive = (Boolean) user.get("isActive");

                    if (email != null && !email.isBlank() && Boolean.TRUE.equals(isActive)) {
                        boolean isAdmin = "ADMIN".equalsIgnoreCase(recipientRole);
                        if (!isAdmin || includeAdmins) {
                            recipientEmails.add(email.trim());
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.warn(
                    "Failed to query IAM service users for broadcast: {}. Falling back to default"
                        + " admin.",
                    ex.getMessage());
            recipientEmails.add("admin@amr.dev");
        }

        return recipientEmails;
    }
}
