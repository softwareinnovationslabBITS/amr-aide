package com.aide.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtpEmailRequest {
    private String email;
    private String otp;
    private String purpose; // LOGIN or RESET_PASSWORD
    private String firstName;
}

