package com.aide.notification.service;

import com.aide.notification.dto.JobLifecycleEmailRequest;
import com.aide.notification.dto.OtpEmailRequest;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailSenderService {

    private final JavaMailSender mailSender;

    @Value("${mail.from.email:noreply.amraide@gmail.com}")
    private String fromEmail;

    @Value("${mail.from.name:AMR AIDE Notifications}")
    private String fromName;

    @Async
    public void sendOtpEmail(OtpEmailRequest req) {
        String recipient = req.getEmail();
        String purposeTitle;
        if ("SIGNUP".equalsIgnoreCase(req.getPurpose())) {
            purposeTitle = "Your Account Verification Code";
        } else if ("RESET_PASSWORD".equalsIgnoreCase(req.getPurpose())) {
            purposeTitle = "Password Reset Code";
        } else {
            purposeTitle = "Verification Code";
        }

        String greeting = req.getFirstName() != null && !req.getFirstName().isBlank()
                ? "Hello " + req.getFirstName() + ","
                : "Hello,";

        String expiryMinutes = "10";

        String htmlContent = "<div style=\"font-family: Arial, sans-serif; max-width: 580px; margin: 0 auto; padding: 24px; border: 1px solid #e2e8f0; border-radius: 8px; background-color: #ffffff;\">"
                + "<div style=\"border-bottom: 2px solid #505081; padding-bottom: 12px; margin-bottom: 20px;\">"
                + "<h2 style=\"color: #272757; margin: 0;\">AMR AIDE Security</h2>"
                + "</div>"
                + "<p style=\"color: #334155; font-size: 15px;\">" + greeting + "</p>"
                + "<p style=\"color: #334155; font-size: 14px;\">Please use the following single-use verification code for " + purposeTitle.toLowerCase() + ":</p>"
                + "<div style=\"text-align: center; margin: 28px 0;\">"
                + "<span style=\"display: inline-block; font-size: 32px; font-weight: bold; letter-spacing: 8px; color: #505081; background: #f1f5f9; padding: 12px 28px; border-radius: 8px; border: 1px dashed #94a3b8;\">"
                + req.getOtp()
                + "</span>"
                + "</div>"
                + "<p style=\"color: #64748b; font-size: 13px;\">This code is valid for <b>" + expiryMinutes + " minutes</b>. If you did not initiate this request, please contact your administrator immediately.</p>"

                + "</div>";

        sendEmail(recipient, purposeTitle + " - " + req.getOtp(), htmlContent, "OTP Code: " + req.getOtp());
    }

    @Async
    public void sendJobLifecycleEmail(JobLifecycleEmailRequest req) {
        String recipient = req.getToEmail();
        if (recipient == null || recipient.isBlank()) {
            log.info("No recipient email specified for ingestion job={}. Skipping email notification.", req.getJobId());
            return;
        }

        String event = req.getEventType() != null ? req.getEventType().toUpperCase() : "UPDATE";
        String subject = "Ingestion Job " + event + ": " + req.getFileName() + " (" + req.getDomain() + ")";

        String statusBadgeColor = "COMPLETED".equals(event) || "PROCESSED".equals(event) ? "#10b981" : ("FAILED".equals(event) ? "#ef4444" : "#3b82f6");

        String metricsHtml = "";
        if (!"STARTED".equals(event)) {
            metricsHtml = (req.getTotalRows() != null ? "<p style=\"margin: 4px 0;\"><b>Total Records:</b> " + req.getTotalRows() + "</p>" : "")
                    + (req.getPersistedRows() != null ? "<p style=\"margin: 4px 0;\"><b>Persisted:</b> " + req.getPersistedRows() + "</p>" : "")
                    + (req.getFailedRows() != null ? "<p style=\"margin: 4px 0;\"><b>Errors/Skipped:</b> " + req.getFailedRows() + "</p>" : "")
                    + (req.getDurationSeconds() != null ? "<p style=\"margin: 4px 0;\"><b>Duration:</b> " + req.getDurationSeconds() + " seconds</p>" : "");
        }

        String messageDescription = "STARTED".equals(event)
                ? "Dataset ingestion job has been successfully queued and started."
                : "Ingestion status update for dataset <b>" + req.getFileName() + "</b>:";

        String htmlContent = "<div style=\"font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; padding: 24px; border: 1px solid #e2e8f0; border-radius: 8px; background-color: #ffffff;\">"
                + "<div style=\"display: flex; justify-content: space-between; align-items: center; border-bottom: 2px solid #505081; padding-bottom: 12px; margin-bottom: 20px;\">"
                + "<h2 style=\"color: #272757; margin: 0;\">Dataset Ingestion Report</h2>"
                + "</div>"
                + "<p style=\"color: #334155; font-size: 15px;\">" + messageDescription + "</p>"
                + "<div style=\"background-color: #f8fafc; padding: 16px; border-radius: 8px; border: 1px solid #e2e8f0; margin: 16px 0;\">"
                + "<p style=\"margin: 4px 0;\"><b>Job ID:</b> <span style=\"font-family: monospace;\">" + req.getJobId() + "</span></p>"
                + "<p style=\"margin: 4px 0;\"><b>Domain:</b> " + req.getDomain() + "</p>"
                + "<p style=\"margin: 4px 0;\"><b>Dataset:</b> " + req.getFileName() + "</p>"
                + "<p style=\"margin: 4px 0;\"><b>Status:</b> <span style=\"color: #ffffff; background-color: " + statusBadgeColor + "; padding: 3px 8px; border-radius: 4px; font-weight: bold; font-size: 12px;\">" + event + "</span></p>"
                + metricsHtml
                + "</div>"
                + "<p style=\"color: #64748b; font-size: 13px;\">You can review ingestion details and analytical breakdowns directly in AMR AIDE.</p>"

                + "</div>";

        sendEmail(recipient, subject, htmlContent, "Job " + req.getJobId() + " " + event);
    }

    @Async
    public void sendBroadcastEmail(List<String> recipients, String subject, String messageText) {
        log.info("Sending broadcast announcement '{}' to {} recipients", subject, recipients.size());

        String htmlContent = "<div style=\"font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; padding: 24px; border: 1px solid #e2e8f0; border-radius: 8px; background-color: #ffffff;\">"
                + "<div style=\"border-bottom: 2px solid #505081; padding-bottom: 12px; margin-bottom: 20px;\">"
                + "<h2 style=\"color: #272757; margin: 0;\">AMR AIDE System Announcement</h2>"
                + "</div>"
                + "<h3 style=\"color: #505081; margin-top: 0;\">" + subject + "</h3>"
                + "<div style=\"color: #334155; font-size: 15px; line-height: 1.6; white-space: pre-wrap;\">"
                + messageText
                + "</div>"

                + "</div>";

        for (String recipient : recipients) {
            sendEmail(recipient, subject, htmlContent, messageText);
        }
    }

    private void sendEmail(String toEmail, String subject, String htmlContent, String logSummary) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, fromName);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            log.info("Email dispatched successfully to {} with subject '{}'", toEmail, subject);
        } catch (Exception ex) {
            log.warn("[EMAIL-FALLBACK] SMTP transmission to {} failed ({}). Fallback message:\nSubject: {}\nSummary: {}",
                    toEmail, ex.getMessage(), subject, logSummary);
        }
    }
}

