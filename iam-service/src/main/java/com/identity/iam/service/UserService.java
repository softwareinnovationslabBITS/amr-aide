/**
 * Provides CRUD and lifecycle management operations for IAM users.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.service;

import com.identity.iam.dto.UserDto;
import com.identity.iam.entity.User;
import com.identity.iam.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
public class UserService {

    @Autowired
    private UserRepository userRepository;

    /** Returns all non-deleted users as DTOs. */
    public List<UserDto> getAllUsers() {
        log.info("Fetching all users");
        return userRepository.findAll().stream()
                .filter(user -> !user.getIsDeleted())
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /** Returns a single non-deleted user by ID. */
    public UserDto getUserById(Long userId) {
        log.info("Fetching user by ID: {}", userId);
        Optional<User> userOpt = userRepository.findById(userId);

        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("User not found");
        }

        User user = userOpt.get();
        if (user.getIsDeleted()) {
            throw new IllegalArgumentException("User not found");
        }

        return convertToDto(user);
    }

    /** Promotes a VIEWER user to the ADMIN role. */
    public UserDto promoteToAdmin(Long userId) {
        log.info("Promoting user {} to ADMIN role", userId);

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("User not found");
        }

        User user = userOpt.get();

        if (user.getIsDeleted()) {
            throw new IllegalArgumentException("Cannot promote deleted user");
        }

        if ("ADMIN".equals(user.getRole())) {
            throw new IllegalArgumentException("User is already an admin");
        }

        if (!"VIEWER".equals(user.getRole())) {
            throw new IllegalArgumentException("Only VIEWER users can be promoted to ADMIN");
        }

        user.setRole("ADMIN");
        userRepository.save(user);

        log.info("User {} promoted to ADMIN", userId);
        return convertToDto(user);
    }

    /** Soft-deletes a non-admin user. */
    public void deleteUser(Long userId) {
        log.info("Deleting user: {}", userId);

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("User not found");
        }

        User user = userOpt.get();

        if ("ADMIN".equals(user.getRole())) {
            throw new IllegalArgumentException("Cannot delete admin users");
        }

        user.setIsDeleted(true);
        user.setIsActive(false);
        userRepository.save(user);

        log.info("User {} deleted", userId);
    }

    /** Activates a user and resets their failed login counter. */
    public UserDto activateUser(Long userId) {
        log.info("Activating user: {}", userId);

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("User not found");
        }

        User user = userOpt.get();

        if (user.getIsDeleted()) {
            throw new IllegalArgumentException("Cannot activate deleted user");
        }

        user.setIsActive(true);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);

        log.info("User {} activated", userId);
        return convertToDto(user);
    }

    /** Deactivates a user account. */
    public UserDto inactivateUser(Long userId) {
        log.info("Inactivating user: {}", userId);

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("User not found");
        }

        User user = userOpt.get();

        if (user.getIsDeleted()) {
            throw new IllegalArgumentException("Cannot inactivate deleted user");
        }

        Long currentUserId = getCurrentUserId();
        if (currentUserId != null && currentUserId.equals(userId)) {
            throw new IllegalArgumentException("You cannot inactivate your own account");
        }

        user.setIsActive(false);
        userRepository.save(user);

        log.info("User {} inactivated", userId);
        return convertToDto(user);
    }

    private Long getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            return null;
        }

        try {
            return Long.valueOf(auth.getPrincipal().toString());
        } catch (NumberFormatException ex) {
            log.warn("Unable to parse authenticated user id: {}", auth.getPrincipal());
            return null;
        }
    }

    /** Checks whether at least one active admin user exists. */
    public boolean adminExists() {
        return userRepository.findAll().stream()
                .anyMatch(user -> "ADMIN".equals(user.getRole()) && !user.getIsDeleted());
    }

    private UserDto convertToDto(User user) {
        String fullName = "";
        if (user.getFirstName() != null && !user.getFirstName().isEmpty()) {
            fullName += user.getFirstName();
        }
        if (user.getLastName() != null && !user.getLastName().isEmpty()) {
            if (!fullName.isEmpty()) {
                fullName += " ";
            }
            fullName += user.getLastName();
        }

        return UserDto.builder()
                .id(user.getId())
                .username(fullName)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .role(user.getRole())
                .isActive(user.getIsActive())
                .createdAt(user.getCreatedAt())
                .lastLogin(user.getLastLogin())
                .build();
    }
}
