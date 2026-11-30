/**
 * Generic success response DTO carrying a message and a server-side timestamp.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.dto;

import lombok.Getter;

@Getter
public class SuccessResponse {

    private String message;
    private long timestamp;

    /** Creates a success response with a message and current timestamp. */
    public SuccessResponse(String message) {
        this.message = message;
        this.timestamp = System.currentTimeMillis();
    }
}
