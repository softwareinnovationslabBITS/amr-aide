/**
 * DTO carrying the JWT access token and user profile returned after a successful authentication.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponse {

    private String accessToken;
    private long expiresIn;
    private Long userId;
    private String email;
    private String role;
    private String firstName;
    private String lastName;
    private Boolean requireOtp;
    private String message;

    public AuthResponse(String accessToken, long expiresIn, Long userId, String email, String role, String firstName, String lastName) {
        this.accessToken = accessToken;
        this.expiresIn = expiresIn;
        this.userId = userId;
        this.email = email;
        this.role = role;
        this.firstName = firstName;
        this.lastName = lastName;
        this.requireOtp = false;
        this.message = null;
    }
}
