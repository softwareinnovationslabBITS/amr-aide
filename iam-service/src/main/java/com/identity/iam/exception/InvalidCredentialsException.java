/**
 * Exception thrown when login credentials are invalid, carrying the number of remaining attempts.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.exception;

public class InvalidCredentialsException extends RuntimeException {

    private final Integer attemptsRemaining;

    /** Creates an invalid credentials exception with remaining attempt count. */
    public InvalidCredentialsException(String message, Integer attemptsRemaining) {
        super(message);
        this.attemptsRemaining = attemptsRemaining;
    }

    /** Returns the number of login attempts remaining before account lockout. */
    public Integer getAttemptsRemaining() {
        return attemptsRemaining;
    }
}
