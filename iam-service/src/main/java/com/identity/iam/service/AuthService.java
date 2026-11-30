/**
 * Handles user signup and login, including password validation, account locking, and JWT issuance.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.identity.iam.config.JwtTokenProvider;
import com.identity.iam.dto.AuthResponse;
import com.identity.iam.dto.ForgotPasswordRequest;
import com.identity.iam.dto.LoginRequest;
import com.identity.iam.dto.ResetPasswordRequest;
import com.identity.iam.dto.SignupRequest;
import com.identity.iam.dto.SignupResponse;
import com.identity.iam.dto.SuccessResponse;
import com.identity.iam.dto.VerifyOtpRequest;
import com.identity.iam.entity.User;
import com.identity.iam.exception.InvalidCredentialsException;
import com.identity.iam.repository.UserRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@Transactional
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;

    @Autowired private UserRepository userRepository;

    @Autowired private JwtTokenProvider jwtTokenProvider;

    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private StringRedisTemplate redisTemplate;

    @PersistenceContext private EntityManager entityManager;

    @Value("${jwt.access-token-expiration}")
    private long accessTokenExpiration;

    @Value("${notification.service.url}")
    private String notificationServiceUrl;

    @Value("${auth.otp.enabled:true}")
    private boolean authOtpEnabled;

    private final RestTemplate restTemplate = new RestTemplate();
    private final SecureRandom secureRandom = new SecureRandom();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Registers a new user or initiates OTP verification for account creation. */
    public SignupResponse signup(SignupRequest request) throws Exception {
        String email = request.getEmail().toLowerCase().trim();
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already exists");
        }

        if (authOtpEnabled) {
            String otp = generateOtp();
            redisTemplate.opsForValue().set("otp:signup:" + email, otp, Duration.ofMinutes(10));

            Map<String, String> pendingUser =
                    Map.of(
                            "email",
                            email,
                            "password",
                            passwordEncoder.encode(request.getPassword()),
                            "firstName",
                            request.getFirstName() != null ? request.getFirstName() : "",
                            "lastName",
                            request.getLastName() != null ? request.getLastName() : "");
            redisTemplate
                    .opsForValue()
                    .set(
                            "signup:pending:" + email,
                            objectMapper.writeValueAsString(pendingUser),
                            Duration.ofMinutes(10));

            dispatchOtpEmail(email, otp, "SIGNUP", request.getFirstName());
            log.info("Signup OTP generated and dispatched to: {}", email);

            return SignupResponse.builder()
                    .requireOtp(true)
                    .email(email)
                    .message("Verification code sent to your email to complete registration")
                    .build();
        }

        User user =
                User.builder()
                        .email(email)
                        .password(passwordEncoder.encode(request.getPassword()))
                        .firstName(request.getFirstName())
                        .lastName(request.getLastName())
                        .role("VIEWER")
                        .isActive(true)
                        .isDeleted(false)
                        .failedLoginAttempts(0)
                        .build();

        user = userRepository.save(user);
        log.info("User created successfully with ID: {}", user.getId());

        return SignupResponse.builder()
                .requireOtp(false)
                .message("Account created successfully. Please login with your credentials.")
                .userId(user.getId())
                .email(user.getEmail())
                .role(user.getRole())
                .build();
    }

    /** Verifies the 6-digit OTP code and completes account registration. */
    public SignupResponse verifySignupOtp(VerifyOtpRequest request) throws Exception {
        String email = request.getEmail().toLowerCase().trim();
        String otpKey = "otp:signup:" + email;
        validateOtpWithAttemptLimit("signup", email, request.getOtp(), otpKey);

        String pendingKey = "signup:pending:" + email;
        String pendingJson = redisTemplate.opsForValue().get(pendingKey);
        if (pendingJson == null) {
            log.warn("Registration session expired for: {}", email);
            throw new IllegalStateException("Registration session expired. Please register again.");
        }

        Map<String, String> pendingUser =
                objectMapper.readValue(pendingJson, new TypeReference<Map<String, String>>() {});

        User user =
                User.builder()
                        .email(pendingUser.get("email"))
                        .password(pendingUser.get("password"))
                        .firstName(pendingUser.get("firstName"))
                        .lastName(pendingUser.get("lastName"))
                        .role("VIEWER")
                        .isActive(true)
                        .isDeleted(false)
                        .failedLoginAttempts(0)
                        .build();

        user = userRepository.save(user);
        redisTemplate.delete(otpKey);
        redisTemplate.delete(pendingKey);
        log.info("User registered successfully via OTP with ID: {}", user.getId());

        return SignupResponse.builder()
                .requireOtp(false)
                .message(
                        "Account verified and created successfully. Please login with your"
                            + " credentials.")
                .userId(user.getId())
                .email(user.getEmail())
                .role(user.getRole())
                .build();
    }

    /**
     * Simple Login: Authenticates user with email and password and directly returns JWT access
     * token.
     */
    @Transactional(
            noRollbackFor = {
                IllegalArgumentException.class,
                IllegalStateException.class,
                InvalidCredentialsException.class
            })
    public AuthResponse login(LoginRequest request) throws Exception {
        Optional<User> userOpt = userRepository.findByEmail(request.getEmail());

        if (userOpt.isEmpty()) {
            log.warn("Login attempt for non-existent user");
            throw new IllegalArgumentException("Invalid credentials");
        }

        User user = userOpt.get();

        if (user.getIsDeleted() != null && user.getIsDeleted()) {
            log.warn("Login attempt for deleted user");
            throw new IllegalArgumentException("Invalid credentials");
        }

        if (user.getIsActive() == null || !user.getIsActive()) {
            String lockedMessage = "Your account is inactive. Please contact your administrator.";
            if (user.getFailedLoginAttempts() != null
                    && user.getFailedLoginAttempts() >= MAX_FAILED_ATTEMPTS) {
                lockedMessage =
                        "Your account has been locked after multiple failed login attempts. Please"
                            + " contact your administrator to reactivate it.";
            }
            log.warn("Login attempt for disabled user");
            throw new IllegalStateException(lockedMessage);
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            log.warn("Invalid password attempt");

            int attempts =
                    (user.getFailedLoginAttempts() != null) ? user.getFailedLoginAttempts() : 0;
            int incremented = attempts + 1;
            user.setFailedLoginAttempts(incremented);

            if (incremented >= MAX_FAILED_ATTEMPTS) {
                user.setIsActive(false);
            }

            userRepository.save(user);
            entityManager.flush();

            if (incremented >= MAX_FAILED_ATTEMPTS) {
                log.warn("User locked after {} failed login attempts", incremented);
                throw new IllegalStateException(
                        "Your account has been locked after multiple failed login attempts. Please"
                            + " contact your administrator to reactivate it.");
            }

            int attemptsRemaining = MAX_FAILED_ATTEMPTS - incremented;
            String message = "Invalid credentials";
            if (attemptsRemaining > 0) {
                message +=
                        String.format(
                                " (%d attempt%s remaining)",
                                attemptsRemaining, attemptsRemaining == 1 ? "" : "s");
            }

            throw new InvalidCredentialsException(message, attemptsRemaining);
        }

        user.setFailedLoginAttempts(0);
        user.setLastLogin(LocalDateTime.now());
        userRepository.save(user);

        log.info("User logged in successfully: {}", user.getEmail());
        return generateTokens(user);
    }

    public AuthResponse verifyLoginOtp(VerifyOtpRequest request) {
        String key = "otp:login:" + request.getEmail().toLowerCase().trim();
        validateOtpWithAttemptLimit("login", request.getEmail(), request.getOtp(), key);

        User user =
                userRepository
                        .findByEmail(request.getEmail().trim())
                        .orElseThrow(() -> new IllegalArgumentException("User not found"));

        log.info("User {} successfully verified login OTP", user.getEmail());
        return generateTokens(user);
    }

    public SuccessResponse requestPasswordReset(ForgotPasswordRequest request) {
        Optional<User> userOpt = userRepository.findByEmail(request.getEmail().trim());
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (user.getIsActive() != null
                    && user.getIsActive()
                    && (user.getIsDeleted() == null || !user.getIsDeleted())) {
                String otp = generateOtp();
                redisTemplate
                        .opsForValue()
                        .set(
                                "otp:reset:" + user.getEmail().toLowerCase().trim(),
                                otp,
                                Duration.ofMinutes(10));
                dispatchOtpEmail(user.getEmail(), otp, "RESET_PASSWORD", user.getFirstName());
            }
        }
        return new SuccessResponse(
                "If an active account with that email exists, a password reset code has been"
                    + " sent.");
    }

    public SuccessResponse resetPasswordWithOtp(ResetPasswordRequest request) {
        String key = "otp:reset:" + request.getEmail().toLowerCase().trim();
        validateOtpWithAttemptLimit("reset", request.getEmail(), request.getOtp(), key);

        User user =
                userRepository
                        .findByEmail(request.getEmail().trim())
                        .orElseThrow(() -> new IllegalArgumentException("User not found"));

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setFailedLoginAttempts(0);
        user.setIsActive(true);
        userRepository.save(user);

        log.info("Password successfully reset for user: {}", user.getEmail());

        return new SuccessResponse(
                "Password reset successfully. Please sign in with your new credentials.");
    }

    private static final int MAX_OTP_ATTEMPTS = 5;

    private void validateOtpWithAttemptLimit(
            String purpose, String email, String providedOtp, String otpKey) {
        String cleanEmail = email != null ? email.toLowerCase().trim() : "";
        String attemptKey = "otp:attempts:" + purpose + ":" + cleanEmail;
        String attemptsStr = redisTemplate.opsForValue().get(attemptKey);
        int currentAttempts = attemptsStr != null ? Integer.parseInt(attemptsStr) : 0;

        if (currentAttempts >= MAX_OTP_ATTEMPTS) {
            redisTemplate.delete(otpKey);
            log.warn(
                    "Account {} locked for OTP verification ({}) due to too many failed attempts",
                    cleanEmail,
                    purpose);
            throw new InvalidCredentialsException(
                    "Maximum verification attempts exceeded. Code invalidated. Please request a new"
                        + " code.",
                    0);
        }

        String cachedOtp = redisTemplate.opsForValue().get(otpKey);
        if (cachedOtp == null || !cachedOtp.equals(providedOtp != null ? providedOtp.trim() : "")) {
            Long newAttempts = redisTemplate.opsForValue().increment(attemptKey);
            if (newAttempts != null && newAttempts == 1) {
                redisTemplate.expire(attemptKey, Duration.ofMinutes(15));
            }
            int remaining =
                    Math.max(
                            0,
                            MAX_OTP_ATTEMPTS
                                    - (newAttempts != null
                                            ? newAttempts.intValue()
                                            : currentAttempts + 1));
            if (remaining <= 0) {
                redisTemplate.delete(otpKey);
                log.warn(
                        "Exceeded maximum OTP attempts for {} (purpose: {}). Code invalidated.",
                        cleanEmail,
                        purpose);
                throw new InvalidCredentialsException(
                        "Maximum verification attempts exceeded. Code invalidated. Please request a"
                            + " new code.",
                        0);
            }
            log.warn(
                    "Invalid verification code for email: {} (purpose: {}, remaining: {})",
                    cleanEmail,
                    purpose,
                    remaining);
            throw new InvalidCredentialsException(
                    "Invalid or expired verification code ("
                            + remaining
                            + " attempt"
                            + (remaining == 1 ? "" : "s")
                            + " remaining)",
                    remaining);
        }

        redisTemplate.delete(attemptKey);
        redisTemplate.delete(otpKey);
    }

    private String generateOtp() {
        return String.format("%06d", secureRandom.nextInt(1000000));
    }

    private void dispatchOtpEmail(String email, String otp, String purpose, String firstName) {
        try {
            Map<String, String> payload =
                    Map.of(
                            "email", email,
                            "otp", otp,
                            "purpose", purpose,
                            "firstName", firstName != null ? firstName : "");
            restTemplate.postForEntity(
                    notificationServiceUrl + "/api/notifications/email/otp", payload, Void.class);
            log.info("Dispatched OTP ({}) email to {}", purpose, email);
        } catch (Exception ex) {
            log.warn(
                    "Failed to dispatch OTP email via notification-service for {}: {}",
                    email,
                    ex.getMessage());
        }
    }

    private AuthResponse generateTokens(User user) {
        String accessToken =
                jwtTokenProvider.generateAccessToken(
                        user.getId().toString(), user.getEmail(), user.getRole());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .expiresIn((int) (accessTokenExpiration / 1000))
                .userId(user.getId())
                .email(user.getEmail())
                .role(user.getRole())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .requireOtp(false)
                .build();
    }
}
