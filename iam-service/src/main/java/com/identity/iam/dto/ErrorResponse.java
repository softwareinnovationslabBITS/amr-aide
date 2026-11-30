/**
 * DTO representing an error response with a message, timestamp, and optional remaining login attempts.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.dto;

import lombok.Getter;

@Getter
public class ErrorResponse {

    private String error;
    private long timestamp;
    private Integer attemptsRemaining;

    /** Creates an error response with a message and current timestamp. */
    public ErrorResponse(String error) {
        this.error = error;
        this.timestamp = System.currentTimeMillis();
    }

    /** Creates an error response with remaining login attempts. */
    public ErrorResponse(String error, Integer attemptsRemaining) {
        this.error = error;
        this.attemptsRemaining = attemptsRemaining;
        this.timestamp = System.currentTimeMillis();
    }
}
