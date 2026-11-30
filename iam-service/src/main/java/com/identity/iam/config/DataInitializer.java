/**
 * Seeds the database with a default admin user if none exists on application startup.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.config;

import com.identity.iam.entity.User;
import com.identity.iam.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Slf4j
@Configuration
public class DataInitializer {

    @Value("${app.admin.password}")
    private String adminPassword;

    @Value("${app.admin.email}")
    private String adminEmail;

    /** Creates a default admin user if none exists in the database. */
    @Bean
    public ApplicationRunner initializeData(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            boolean adminExists = userRepository.findAll().stream()
                    .anyMatch(user -> "ADMIN".equals(user.getRole()) && !user.getIsDeleted());

            if (!adminExists) {
                log.info("No admin user found. Creating default admin user...");

                User adminUser = User.builder()
                        .email(adminEmail)
                        .password(passwordEncoder.encode(adminPassword))
                        .firstName("Default")
                        .lastName("Administrator")
                        .role("ADMIN")
                        .isActive(true)
                        .failedLoginAttempts(0)
                        .isDeleted(false)
                        .build();

                userRepository.save(adminUser);
                log.info("Default admin user created successfully");
                log.info("Admin email: {}", adminEmail);
            } else {
                log.info("Admin user already exists. Skipping default user creation.");
            }
        };
    }
}
