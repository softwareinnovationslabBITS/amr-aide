/**
 * DTO returned after a successful user registration, containing the new user's ID, email, and role.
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
public class SignupResponse {

    private String message;
    private Long userId;
    private String email;
    private String role;
    private Boolean requireOtp;
}
