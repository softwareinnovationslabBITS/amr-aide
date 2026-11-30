/**
 * Spring Data JPA repository for User entities, providing lookup by email.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.repository;

import com.identity.iam.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    /** Finds a user by their email address. */
    Optional<User> findByEmail(String email);
    /** Checks whether a user with the given email already exists. */
    boolean existsByEmail(String email);
}
