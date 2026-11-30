package com.processing.query.repository;

import com.processing.query.entity.ConversationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConversationRepository extends JpaRepository<ConversationEntity, UUID> {
    List<ConversationEntity> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<ConversationEntity> findByIdAndUserId(UUID id, Long userId);
}

