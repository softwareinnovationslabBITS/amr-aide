/**
 * Handles authentication endpoints: signup, login, token extension, token validation, and identity queries.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.controller;

import com.identity.iam.dto.AuthResponse;
import com.identity.iam.dto.ErrorResponse;
import com.identity.iam.dto.ForgotPasswordRequest;
import com.identity.iam.dto.LoginRequest;
import com.identity.iam.dto.ResetPasswordRequest;
import com.identity.iam.dto.SignupRequest;
import com.identity.iam.dto.SignupResponse;
import com.identity.iam.dto.SuccessResponse;
import com.identity.iam.dto.VerifyOtpRequest;
import com.identity.iam.service.AuthService;
import com.identity.iam.service.TokenBlacklistService;
import com.identity.iam.config.JwtTokenProvider;
import com.identity.iam.entity.User;
import com.identity.iam.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.identity.iam.exception.InvalidCredentialsException;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    @Value("${jwt.access-token-expiration}")
    private long accessTokenExpiration;

    /** Registers a new VIEWER account. */
    @PostMapping("/signup")
    public ResponseEntity<?> signup(@Valid @RequestBody SignupRequest request) {
        try {
            SignupResponse response = authService.signup(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (IllegalArgumentException e) {
            log.warn("Signup validation error: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            log.error("Signup error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Signup failed"));
        }
    }

    /** Verifies signup OTP and creates the account. */
    @PostMapping("/signup/verify-otp")
    public ResponseEntity<?> verifySignupOtp(@Valid @RequestBody VerifyOtpRequest request) {
        try {
            SignupResponse response = authService.verifySignupOtp(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (InvalidCredentialsException e) {
            log.warn("Invalid signup OTP: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (IllegalStateException e) {
            log.warn("Signup session expired: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            log.error("Verify signup OTP error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Verification failed"));
        }
    }

    /** Authenticates a user and returns a JWT access token. */
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        try {
            AuthResponse response = authService.login(request);
            return ResponseEntity.ok(response);
        } catch (IllegalStateException e) {
            log.warn("Login blocked: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.LOCKED)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (InvalidCredentialsException e) {
            log.warn("Login failed: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse(e.getMessage(), e.getAttemptsRemaining()));
        } catch (IllegalArgumentException e) {
            log.warn("Login validation error: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse("Invalid credentials"));
        } catch (Exception e) {
            log.error("Login error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Login failed"));
        }
    }

    /** Verifies the 6-digit OTP code and returns access token. */
    @PostMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        try {
            AuthResponse response = authService.verifyLoginOtp(request);
            return ResponseEntity.ok(response);
        } catch (InvalidCredentialsException e) {
            log.warn("Verify OTP failed: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (IllegalArgumentException e) {
            log.warn("Verify OTP invalid: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            log.error("Verify OTP error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Verification failed"));
        }
    }

    /** Initiates self-service password reset. */
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        try {
            SuccessResponse response = authService.requestPasswordReset(request);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Forgot password error", e);
            return ResponseEntity.ok(new SuccessResponse("If an active account with that email exists, a password reset code has been sent."));
        }
    }

    /** Completes self-service password reset with OTP. */
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        try {
            SuccessResponse response = authService.resetPasswordWithOtp(request);
            return ResponseEntity.ok(response);
        } catch (InvalidCredentialsException e) {
            log.warn("Reset password invalid credentials: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (IllegalArgumentException e) {
            log.warn("Reset password invalid: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            log.error("Reset password error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Password reset failed"));
        }
    }

    /** Issues a new access token using the current non-expired token. */
    @PostMapping("/extend-token")
    public ResponseEntity<?> extendToken(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            log.info("Token extension request received");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                log.warn("Extend: Missing or invalid authorization header");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Missing or invalid token"));
            }

            String token = authHeader.substring(7);
            if (tokenBlacklistService.isBlacklisted(token)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Token is revoked"));
            }

            Claims claims;
            Long userId = null;
            try {
                claims = jwtTokenProvider.validateAndGetClaims(token);
                String subject = claims.getSubject();
                if (subject != null && !subject.isBlank()) {
                    userId = Long.parseLong(subject);
                }
            } catch (ExpiredJwtException e) {
                log.warn("Extend: Cannot extend - token already expired");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Token already expired. Please login again."));
            } catch (NumberFormatException e) {
                log.warn("Extend: Token subject is not a valid userId");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Invalid token subject"));
            } catch (JwtException e) {
                log.warn("Extend: Invalid token - {}", e.getMessage());
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Invalid token"));
            }

            String firstName = null;
            String lastName = null;
            if (userId != null) {
                java.util.Optional<User> userOpt = userRepository.findById(userId);
                if (userOpt.isPresent()) {
                    firstName = userOpt.get().getFirstName();
                    lastName = userOpt.get().getLastName();
                }
            }

            String newToken = jwtTokenProvider.generateAccessToken(
                    claims.getSubject(),
                    (String) claims.get("email"),
                    (String) claims.get("role")
            );

            return ResponseEntity.ok(new AuthResponse(
                    newToken,
                    (int) (accessTokenExpiration / 1000),
                    userId,
                    (String) claims.get("email"),
                    (String) claims.get("role"),
                    firstName,
                    lastName
            ));

        } catch (Exception e) {
            log.error("Extend-token error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Token extension failed"));
        }
    }

    /** Returns the IAM service health status. */
    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(new SuccessResponse("IAM Service is healthy"));
    }

    /** Returns the current user's identity from gateway-injected headers. */
    @GetMapping("/whoami")
    public ResponseEntity<?> whoami(HttpServletRequest request) {
        String userId = request.getHeader("X-User-ID");
        String email = request.getHeader("X-User-Email");
        String role = request.getHeader("X-User-Role");
        return ResponseEntity.ok(Map.of(
                "userId", userId != null ? userId : "",
                "email", email != null ? email : "",
                "role", role != null ? role : ""
        ));
    }

    /** Revokes the supplied access token until it naturally expires. */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse("Missing or invalid token"));
        }
        String token = authHeader.substring(7);
        try {
            jwtTokenProvider.validateAndGetClaims(token);
            tokenBlacklistService.blacklistToken(token);
            return ResponseEntity.ok(new SuccessResponse("Logged out successfully"));
        } catch (ExpiredJwtException e) {
            // Logout is idempotent: if token already expired, client can still clear local session.
            return ResponseEntity.ok(new SuccessResponse("Token already expired; logout completed"));
        } catch (JwtException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponse("Invalid token"));
        }
    }

    /** Verifies the caller has the ADMIN role. */
    @GetMapping("/admin-check")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> adminCheck(HttpServletRequest request) {
        String email = request.getHeader("X-User-Email");
        return ResponseEntity.ok(Map.of(
                "message", "Admin access confirmed",
                "email", email != null ? email : ""
        ));
    }

    /** Validates the supplied token and returns remaining session metadata. */
    @GetMapping("/validate")
    public ResponseEntity<?> validateToken(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                log.warn("Validation: Missing or invalid authorization header");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("valid", false, "error", "Missing or invalid token"));
            }

            String token = authHeader.substring(7);
            if (tokenBlacklistService.isBlacklisted(token)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("valid", false, "error", "Token is revoked"));
            }

            Claims claims;
            try {
                claims = jwtTokenProvider.validateAndGetClaims(token);
            } catch (ExpiredJwtException e) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("valid", false, "error", "Token expired"));
            } catch (JwtException e) {
                log.warn("Validation: Invalid token - {}", e.getMessage());
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("valid", false, "error", "Invalid token"));
            }

            long expiresAt = claims.getExpiration().getTime();
            long now = System.currentTimeMillis();
            long remaining = Math.max(0L, expiresAt - now);

            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "status", "valid",
                    "remainingTime", remaining,
                    "expiryTime", expiresAt,
                    "showExtendModal", remaining <= 300_000L));
        } catch (Exception e) {
            log.error("Validation: Unexpected error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("valid", false, "error", "Validation failed"));
        }
    }
}
