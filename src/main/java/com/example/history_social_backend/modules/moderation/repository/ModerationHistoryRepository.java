
package com.example.history_social_backend.modules.moderation.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.history_social_backend.modules.moderation.domain.ModerationHistory;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ModerationHistoryRepository extends JpaRepository<ModerationHistory, UUID> {

    Page<ModerationHistory> findByTargetTypeAndTargetId(
            ModerationTargetType targetType,
            UUID targetId,
            Pageable pageable
    );

    Page<ModerationHistory> findByChangedBy(
            UUID changedBy,
            Pageable pageable
    );
}
