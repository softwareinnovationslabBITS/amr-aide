package com.processing.query.repository;

import com.processing.query.entity.TurnEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TurnRepository extends JpaRepository<TurnEntity, UUID> {
    List<TurnEntity> findByConversationIdOrderByTurnIndexAsc(UUID conversationId);
    void deleteByConversationId(UUID conversationId);
}
