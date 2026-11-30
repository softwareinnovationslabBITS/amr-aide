package com.aide.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BroadcastEmailRequest {
    private String subject;
    private String message;
    private Boolean includeAdmins;
}

